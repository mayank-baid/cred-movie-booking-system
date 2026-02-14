package com.moviebooking.service;

import com.moviebooking.config.BookingConfig;
import com.moviebooking.dto.BookingRequest;
import com.moviebooking.dto.BookingResponse;
import com.moviebooking.dto.CancellationResponse;
import com.moviebooking.exception.*;
import com.moviebooking.mapper.BookingMapper;
import com.moviebooking.model.*;
import com.moviebooking.model.enums.SeatStatus;
import com.moviebooking.repository.*;
import com.moviebooking.statemachine.BookingStatus;
import com.moviebooking.strategy.CancellationStrategy;
import com.moviebooking.strategy.CancellationStrategyFactory;
import com.moviebooking.validation.BookingValidationUtil;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;


@Service
@RequiredArgsConstructor
@Slf4j
public class BookingService implements IBookingService {

    private final BookingRepository bookingRepository;
    private final EventRepository eventRepository;
    private final SeatRepository seatRepository;
    private final UserRepository userRepository;
    private final TicketRepository ticketRepository;
    private final ISeatLockService seatLockService;
    private final PaymentGatewayClient paymentGatewayClient;
    private final BookingMapper bookingMapper;
    private final BookingValidationUtil validationUtil;
    private final CancellationStrategyFactory cancellationStrategyFactory;
    private final BookingConfig bookingConfig;
    private final BookingExpiryHelper bookingExpiryHelper;
    private final BookingHelper bookingHelper;
    private final Clock clock;
    private final EntityManager entityManager;

    @Override
    @Transactional
    public BookingResponse initiateBooking(BookingRequest request) {
        log.info("Initiating booking: user={}, event={}, seats={}",
                request.getUserId(), request.getEventId(), request.getSeatIds());

        // ── Validate user ──
        User user = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.USER_NOT_FOUND,
                        "User not found: " + request.getUserId()));

        // ── Validate event ──
        Event event = eventRepository.findById(request.getEventId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EVENT_NOT_FOUND,
                        "Event not found: " + request.getEventId()));

        validationUtil.validateEventBookable(event);

        List<String> sortedSeatIds = request.getSeatIds().stream().sorted().toList();

        // ── Fetch and validate seats exist ──
        List<Seat> seats = seatRepository.findByIdInAndEventId(sortedSeatIds, request.getEventId());
        validationUtil.validateSeatsExist(seats, sortedSeatIds);

        // ── Check seat availability via Redis (source of truth for locks) ──
        // If same user already holds active locks, return existing booking.
        Optional<Booking> existingBooking = checkSeatAvailability(seats, request.getUserId());
        if (existingBooking.isPresent()) {
            log.info("Seats already locked by same user. Returning existing booking {}",
                    existingBooking.get().getId());
            return bookingHelper.buildResponse(existingBooking.get());
        }

        // ── Calculate total amount from already-fetched seats (no extra DB call) ──
        BigDecimal totalAmount = seats.stream()
                .map(Seat::getPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // ── Lock duration from config ──
        int lockDurationSec = bookingConfig.getDefaultLockDurationSec();

        // ── Create booking record (INITIATED) ──
        String bookingNumber = bookingHelper.generateBookingNumber();
        LocalDateTime expiry = LocalDateTime.now(clock).plusSeconds(lockDurationSec);

        Booking booking = Booking.builder()
                .bookingNumber(bookingNumber)
                .user(user)
                .event(event)
                .status(BookingStatus.INITIATED)
                .totalAmount(totalAmount)
                .numberOfSeats(sortedSeatIds.size())
                .seatIds(new ArrayList<>(sortedSeatIds))
                .bookingExpiry(expiry)
                .build();

        booking = bookingRepository.save(booking);
        log.info("Created booking {} (INITIATED, number={}, expiry={})",
                booking.getId(), bookingNumber, expiry);


        // ── Acquire locks (Redis + DB) ──
        try {
            seatLockService.acquireLocks(
                    request.getEventId(), sortedSeatIds, booking.getId(),
                    request.getUserId(), lockDurationSec);
        } catch (SeatNotAvailableException e) {
            booking.transitionTo(BookingStatus.CANCELLED);
            bookingRepository.save(booking);
            throw e;
        }
        booking.transitionTo(BookingStatus.LOCKED);

        seats.forEach(entityManager::refresh);

        // ── Atomically decrement available seats (prevents lost-update race condition) ──
        eventRepository.decrementAvailableSeats(event.getId(), sortedSeatIds.size());

        // ── Create payment order with gateway ──
        String paymentOrderId;
        String paymentUrl;
        try {
            paymentOrderId = paymentGatewayClient.createOrder(totalAmount, bookingNumber);
            paymentUrl = paymentGatewayClient.getPaymentUrl(paymentOrderId);
            booking.setPaymentOrderId(paymentOrderId);
        } catch (Exception e) {
            log.error("Failed to create payment order for booking {}: {}", booking.getId(), e.getMessage());
            seatLockService.releaseLocks(request.getEventId(), sortedSeatIds, booking.getId());
            eventRepository.incrementAvailableSeats(event.getId(), sortedSeatIds.size());
            booking.transitionTo(BookingStatus.CANCELLED);
            bookingRepository.save(booking);
            throw new BookingException(ErrorCode.PAYMENT_ORDER_FAILED);
        }

        booking = bookingRepository.save(booking);

        log.info("Booking {} LOCKED. {} seats locked until {}. PaymentOrder={}",
                booking.getId(), sortedSeatIds.size(), expiry, paymentOrderId);

        return bookingMapper.toResponse(booking, event, seats, Collections.emptyList(), paymentUrl);
    }

    // =========================================================================
    // SEAT AVAILABILITY CHECK (Redis = source of truth)
    // =========================================================================

    /**
     * Check seat availability using Redis as the source of truth for locks.
     *
     * For each seat:
     *   1. RESERVED in DB → genuinely taken (payment completed) → reject
     *   2. No Redis lock  → available. If DB says LOCKED, clean up stale state.
     *   3. Same user lock → client retry. Return existing active booking.
     *   4. Other user lock → reject
     *
     * @return existing Booking if all seats are already locked by the same user, empty otherwise
     * @throws SeatNotAvailableException if any seat is held by a different user or is reserved
     */
    private Optional<Booking> checkSeatAvailability(List<Seat> seats, String userId) {
        Booking existingBooking = null;

        for (Seat seat : seats) {
            if (seat.getStatus() == SeatStatus.RESERVED) {
                throw new SeatNotAvailableException(ErrorCode.SEAT_ALREADY_RESERVED);
            }

            String eventId = seat.getEvent().getId();
            Optional<ISeatLockService.SeatLockInfo> lockInfo =
                    seatLockService.getLockInfo(eventId, seat.getId());

            if (lockInfo.isEmpty()) {
                // No Redis lock → seat is available.
                // If DB still says LOCKED, it's stale — clean up via bulk SQL.
                // Do NOT mutate the in-memory entity (causes dirty-check flush).
                if (seat.getStatus() == SeatStatus.LOCKED && seat.getBookingId() != null) {
                    log.info("Seat {} has stale DB lock (Redis expired). Releasing.", seat.getSeatNumber());
                    seatLockService.releaseLocks(eventId, List.of(seat.getId()), seat.getBookingId());
                }
                continue;
            }

            ISeatLockService.SeatLockInfo info = lockInfo.get();

            if (info.userId().equals(userId)) {
                // Same user — client retry. Return existing active booking if present.
                if (seat.getBookingId() != null) {
                    Optional<Booking> bookingOpt = bookingRepository.findById(seat.getBookingId());
                    if (bookingOpt.isPresent() && bookingOpt.get().getStatus().isActive()) {
                        existingBooking = bookingOpt.get();
                    }
                }
                continue; // Lua script will overwrite if we proceed
            }

            // Different user holds an active lock
            throw new SeatNotAvailableException(ErrorCode.SEAT_HELD_BY_OTHER_USER);
        }

        return Optional.ofNullable(existingBooking);
    }

    // =========================================================================
    // 2. CONFIRM BOOKING (payment webhook — success)
    // =========================================================================

    @Override
    @Transactional
    public BookingResponse confirmBooking(String paymentOrderId, String paymentTxnId) {
        log.info("Confirming booking for paymentOrder={}", paymentOrderId);

        Booking booking = bookingRepository.findByPaymentOrderId(paymentOrderId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.BOOKING_NOT_FOUND,
                        "No booking found for payment order: " + paymentOrderId));

        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            // Same txnId = idempotent retry from gateway — safe to ignore
            if (paymentTxnId.equals(booking.getPaymentTxnId())) {
                log.info("Idempotent webhook retry for booking {}. txnId={}", booking.getId(), paymentTxnId);
                return bookingHelper.buildResponse(booking);
            }
            // Different txnId = user was charged twice — refund the duplicate
            log.warn("Duplicate charge detected for booking {}. Original txnId={}, duplicate txnId={}. Refunding.",
                    booking.getId(), booking.getPaymentTxnId(), paymentTxnId);
            paymentGatewayClient.initiateRefund(paymentTxnId, booking.getTotalAmount());
            return bookingHelper.buildResponse(booking);
        }

        if (booking.getStatus() == BookingStatus.EXPIRED
                || booking.getStatus() == BookingStatus.CANCELLED) {
            log.warn("Payment success for {} booking {}. Initiating auto-refund. txnId={}",
                    booking.getStatus(), booking.getId(), paymentTxnId);
            booking.setPaymentTxnId(paymentTxnId);
            paymentGatewayClient.initiateRefund(paymentTxnId, booking.getTotalAmount());
            bookingRepository.save(booking);
            throw new BookingException(ErrorCode.BOOKING_EXPIRED,
                    "Booking expired before payment was processed. Refund initiated.");
        }

        Event event = booking.getEvent();

        List<String> seatIds = booking.getSeatIds();
        List<Seat> seats = seatRepository.findByIdIn(seatIds);

        // ── State transition: LOCKED → CONFIRMED ──
        booking.transitionTo(BookingStatus.CONFIRMED);
        booking.setPaymentTxnId(paymentTxnId);

        // ── Confirm seats in DB: LOCKED → RESERVED ──
        int confirmed = seatRepository.confirmSeats(booking.getId());
        log.info("Confirmed {} seats for booking {}", confirmed, booking.getId());

        // Bulk SQL updated DB rows — refresh L1 cache to reflect RESERVED status
        seats.forEach(entityManager::refresh);

        // ── Create tickets for each seat (batch insert) ──
        List<Ticket> tickets = seats.stream()
                .map(seat -> Ticket.builder()
                        .ticketNumber(bookingHelper.generateTicketNumber())
                        .event(event)
                        .seat(seat)
                        .booking(booking)
                        .build())
                .toList();
        tickets = ticketRepository.saveAll(tickets);
        booking.getTickets().addAll(tickets);

        bookingRepository.save(booking);

        log.info("Booking {} CONFIRMED with {} tickets", booking.getId(), tickets.size());

        return bookingMapper.toResponse(booking, event, seats, tickets, null);
    }

    // =========================================================================
    // 3. HANDLE PAYMENT FAILURE (webhook)
    // =========================================================================

    @Override
    @Transactional
    public BookingResponse handlePaymentFailure(String paymentOrderId) {
        log.info("Handling payment failure for paymentOrder={}", paymentOrderId);

        Booking booking = bookingRepository.findByPaymentOrderId(paymentOrderId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.BOOKING_NOT_FOUND,
                        "No booking found for payment order: " + paymentOrderId));

        // ── Guard: already expired/cancelled (scheduler or user beat the webhook) ──
        if (booking.getStatus() == BookingStatus.EXPIRED
                || booking.getStatus() == BookingStatus.CANCELLED) {
            log.info("Payment failure webhook for already {} booking {}. No action needed.",
                    booking.getStatus(), booking.getId());
            return bookingHelper.buildResponse(booking);
        }

        Event event = booking.getEvent();
        List<String> seatIds = booking.getSeatIds();

        // ── Fetch seats once (before bulk release) ──
        List<Seat> seats = seatRepository.findByIdIn(seatIds);

        // ── Release seats (Redis + DB) ──
        int released = seatLockService.releaseLocks(event.getId(), seatIds, booking.getId());

        // Bulk SQL updated DB rows — refresh L1 cache to reflect AVAILABLE status
        seats.forEach(entityManager::refresh);

        // ── Atomically restore available seats ──
        eventRepository.incrementAvailableSeats(event.getId(), released);

        // ── Transition to CANCELLED ──
        booking.transitionTo(BookingStatus.CANCELLED);
        booking = bookingRepository.save(booking);

        log.info("Booking {} CANCELLED due to payment failure. Released {} seats.",
                booking.getId(), released);

        return bookingMapper.toResponse(booking, event, seats, Collections.emptyList(), null);
    }

    // =========================================================================
    // 4. CANCEL BOOKING (user-initiated)
    // =========================================================================

    @Override
    @Transactional
    public CancellationResponse cancelBooking(String bookingId, String userId) {
        log.info("Cancelling booking: {} for user: {}", bookingId, userId);

        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.BOOKING_NOT_FOUND));

        // Verify ownership
        if (!booking.getUser().getId().equals(userId)) {
            throw new BookingException(ErrorCode.BOOKING_OWNERSHIP_MISMATCH);
        }

        // ── Validate state transition BEFORE any side effects ──
        // Fail fast if booking is already EXPIRED or CANCELLED (prevents releasing seats then throwing)
        BookingStatus.validateTransition(booking.getStatus(), BookingStatus.CANCELLED);

        Event event = booking.getEvent();
        List<String> seatIds = booking.getSeatIds();

        // ── Calculate refund using strategy pattern ──
        CancellationStrategy strategy = cancellationStrategyFactory.getStrategy(event.getDateTime());
        BigDecimal refundAmount = BigDecimal.ZERO;
        boolean wasConfirmed = booking.getStatus() == BookingStatus.CONFIRMED;

        if (wasConfirmed && booking.getPaymentTxnId() != null) {
            refundAmount = strategy.calculateRefund(booking.getTotalAmount());
        }

        // ── Release seats (Redis + DB) based on current status ──
        int released;
        if (wasConfirmed) {
            released = seatLockService.releaseReservedLocks(event.getId(), seatIds, booking.getId());
        } else {
            released = seatLockService.releaseLocks(event.getId(), seatIds, booking.getId());
        }

        // ── Atomically restore available seats ──
        eventRepository.incrementAvailableSeats(event.getId(), released);

        // ── Transition to CANCELLED — commit state BEFORE refund attempt ──
        // This ensures the booking is cancelled even if the refund call fails/times out.
        booking.transitionTo(BookingStatus.CANCELLED);
        bookingRepository.save(booking);

        // ── Attempt refund (best-effort after state is committed) ──
        // If refund fails, the booking stays cancelled and requires manual reconciliation.
        if (refundAmount.compareTo(BigDecimal.ZERO) > 0) {
            try {
                paymentGatewayClient.initiateRefund(booking.getPaymentTxnId(), refundAmount);
            } catch (Exception e) {
                log.error("REFUND FAILED for booking {}. Amount: {}. TxnId: {}. Manual intervention required. Error: {}",
                        booking.getId(), refundAmount, booking.getPaymentTxnId(), e.getMessage());
            }
        }

        log.info("Booking {} CANCELLED. Released {} seats. Refund: {}",
                bookingId, released, refundAmount);

        return CancellationResponse.builder()
                .bookingId(booking.getId())
                .bookingNumber(booking.getBookingNumber())
                .status(BookingStatus.CANCELLED.name())
                .refundAmount(refundAmount)
                .refundPolicyDescription(strategy.getPolicyDescription())
                .build();
    }

    // =========================================================================
    // 5. EXPIRE BOOKINGS (called by scheduler)
    // =========================================================================

    /**
     * Find and expire all LOCKED bookings past their expiry + grace period.
     * Also cleans up orphaned INITIATED bookings (crashed mid-lock).
     *
     * NOT @Transactional — each booking is expired in its own transaction via BookingExpiryHelper.
     * This prevents one failed expiry from rolling back the entire batch.
     */
    @Override
    public void expireBookings() {
        LocalDateTime cutoff = LocalDateTime.now(clock)
                .minusSeconds(bookingConfig.getPaymentGracePeriodSec());

        // ── Expire LOCKED bookings past their lock duration + grace period ──
        List<Booking> expiredBookings = bookingRepository
                .findByStatusAndBookingExpiryBefore(BookingStatus.LOCKED, cutoff);

        for (Booking booking : expiredBookings) {
            try {
                bookingExpiryHelper.expireSingleBooking(booking.getId());
            } catch (Exception e) {
                log.error("Error expiring booking {}: {}", booking.getId(), e.getMessage());
            }
        }

        if (!expiredBookings.isEmpty()) {
            log.info("Expired {} bookings", expiredBookings.size());
        }

        // ── Clean up orphaned INITIATED bookings (crashed between record creation and lock acquisition) ──
        // Use 2x lock duration as cutoff — generous enough to avoid racing with slow bookings
        LocalDateTime orphanCutoff = LocalDateTime.now(clock)
                .minusSeconds(bookingConfig.getDefaultLockDurationSec() * 2L);
        List<Booking> orphanedBookings = bookingRepository
                .findByStatusAndCreatedAtBefore(BookingStatus.INITIATED, orphanCutoff);

        for (Booking booking : orphanedBookings) {
            try {
                bookingExpiryHelper.cancelOrphanedBooking(booking.getId());
            } catch (Exception e) {
                log.error("Error cancelling orphaned booking {}: {}", booking.getId(), e.getMessage());
            }
        }

        if (!orphanedBookings.isEmpty()) {
            log.info("Cancelled {} orphaned INITIATED bookings", orphanedBookings.size());
        }
    }

    // =========================================================================
    // 6. SIMULATE PAYMENT (dev/test convenience)
    // =========================================================================

    @Override
    @Transactional
    public BookingResponse simulatePayment(String bookingId, boolean success) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.BOOKING_NOT_FOUND));

        String paymentOrderId = booking.getPaymentOrderId();
        if (paymentOrderId == null) {
            throw new BookingException(ErrorCode.PAYMENT_ORDER_FAILED,
                    "Booking has no payment order yet. Is it still INITIATED?");
        }

        if (success) {
            String simulatedTxnId = "SIM-" + java.util.UUID.randomUUID().toString().replace("-", "");
            log.info("Simulating payment SUCCESS for booking {}. txnId={}", bookingId, simulatedTxnId);
            return confirmBooking(paymentOrderId, simulatedTxnId);
        } else {
            log.info("Simulating payment FAILURE for booking {}", bookingId);
            return handlePaymentFailure(paymentOrderId);
        }
    }

    // =========================================================================
    // 7. QUERY BOOKINGS
    // =========================================================================

    @Override
    public BookingResponse getBookingById(String bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.BOOKING_NOT_FOUND));
        return bookingHelper.buildResponse(booking);
    }

    @Override
    public List<BookingResponse> getUserBookings(String userId) {
        userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.USER_NOT_FOUND));

        return bookingRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(bookingHelper::buildResponse)
                .toList();
    }

}
