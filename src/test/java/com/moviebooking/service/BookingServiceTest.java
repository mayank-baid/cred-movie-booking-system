package com.moviebooking.service;

import com.moviebooking.config.BookingConfig;
import com.moviebooking.dto.BookingRequest;
import com.moviebooking.dto.BookingResponse;
import com.moviebooking.dto.CancellationResponse;
import com.moviebooking.exception.*;
import com.moviebooking.mapper.BookingMapper;
import com.moviebooking.model.*;
import com.moviebooking.model.enums.EventType;
import com.moviebooking.model.enums.SeatStatus;
import com.moviebooking.repository.*;
import com.moviebooking.statemachine.BookingStatus;
import com.moviebooking.strategy.CancellationStrategy;
import com.moviebooking.strategy.CancellationStrategyFactory;
import com.moviebooking.validation.BookingValidationUtil;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    @Mock private BookingRepository bookingRepository;
    @Mock private EventRepository eventRepository;
    @Mock private SeatRepository seatRepository;
    @Mock private UserRepository userRepository;
    @Mock private TicketRepository ticketRepository;
    @Mock private ISeatLockService seatLockService;
    @Mock private PaymentGatewayClient paymentGatewayClient;
    @Mock private BookingMapper bookingMapper;
    @Mock private BookingValidationUtil validationUtil;
    @Mock private CancellationStrategyFactory cancellationStrategyFactory;
    @Mock private BookingExpiryHelper bookingExpiryHelper;
    @Mock private BookingHelper bookingHelper;
    @Mock private EntityManager entityManager;

    private BookingService bookingService;

    // ── Test fixtures ──
    private User user;
    private Venue venue;
    private Event event;
    private Seat seat1;
    private Seat seat2;
    private Booking lockedBooking;
    private Booking confirmedBooking;
    private BookingConfig bookingConfig;
    private BookingResponse dummyResponse;

    private static final String USER_ID = "user-001";
    private static final String EVENT_ID = "event-001";
    private static final String SEAT_1_ID = "seat-001";
    private static final String SEAT_2_ID = "seat-002";
    private static final String BOOKING_ID = "booking-001";
    private static final String PAYMENT_ORDER_ID = "order-001";
    private static final String PAYMENT_TXN_ID = "txn-001";
    private static final String PAYMENT_URL = "https://pay.example.com/order-001";

    @BeforeEach
    void setUp() {
        // Config (real object, not mock — tests need its actual behavior)
        bookingConfig = new BookingConfig();
        bookingConfig.setDefaultLockDurationSec(600);
        bookingConfig.setPaymentGracePeriodSec(120);
        bookingConfig.setBookingNumberPrefix("BKG");
        bookingConfig.setTicketNumberPrefix("TKT");

        // Manual constructor injection — no reflection, no @InjectMocks
        bookingService = new BookingService(
                bookingRepository, eventRepository, seatRepository, userRepository,
                ticketRepository, seatLockService, paymentGatewayClient, bookingMapper,
                validationUtil, cancellationStrategyFactory, bookingConfig,
                bookingExpiryHelper, bookingHelper, Clock.systemDefaultZone(), entityManager
        );

        // Entities
        venue = Venue.builder().id("venue-001").name("PVR Cinemas").address("Mall Road").build();

        user = User.builder().id(USER_ID).name("John").email("john@example.com").phone("9999999999").build();

        event = Event.builder()
                .id(EVENT_ID).name("The Dark Knight").venue(venue)
                .dateTime(LocalDateTime.now().plusDays(3))
                .type(EventType.MOVIE).totalSeats(100).availableSeats(100)
                .pricePerSeat(new BigDecimal("450.00"))
                .build();

        seat1 = Seat.builder()
                .id(SEAT_1_ID).seatNumber("A1").event(event)
                .status(SeatStatus.AVAILABLE).price(new BigDecimal("450.00"))
                .build();

        seat2 = Seat.builder()
                .id(SEAT_2_ID).seatNumber("A2").event(event)
                .status(SeatStatus.AVAILABLE).price(new BigDecimal("450.00"))
                .build();

        lockedBooking = Booking.builder()
                .id(BOOKING_ID).bookingNumber("BKG-20260214-abcd1234")
                .user(user).event(event).status(BookingStatus.LOCKED)
                .totalAmount(new BigDecimal("900.00")).numberOfSeats(2)
                .seatIds(new ArrayList<>(List.of(SEAT_1_ID, SEAT_2_ID)))
                .paymentOrderId(PAYMENT_ORDER_ID)
                .bookingExpiry(LocalDateTime.now().plusMinutes(10))
                .tickets(new ArrayList<>())
                .build();

        confirmedBooking = Booking.builder()
                .id(BOOKING_ID).bookingNumber("BKG-20260214-abcd1234")
                .user(user).event(event).status(BookingStatus.CONFIRMED)
                .totalAmount(new BigDecimal("900.00")).numberOfSeats(2)
                .seatIds(new ArrayList<>(List.of(SEAT_1_ID, SEAT_2_ID)))
                .paymentOrderId(PAYMENT_ORDER_ID).paymentTxnId(PAYMENT_TXN_ID)
                .bookingExpiry(LocalDateTime.now().plusMinutes(10))
                .tickets(new ArrayList<>())
                .build();

        dummyResponse = BookingResponse.builder()
                .bookingId(BOOKING_ID).status("LOCKED").build();
    }

    // ── Helper: standard BookingRequest ──
    private BookingRequest buildRequest() {
        return BookingRequest.builder()
                .userId(USER_ID).eventId(EVENT_ID)
                .seatIds(List.of(SEAT_1_ID, SEAT_2_ID))
                .build();
    }

    // ── Helper: stub common initiation dependencies ──
    private void stubInitiateHappyPath() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        when(seatRepository.findByIdInAndEventId(anyList(), eq(EVENT_ID)))
                .thenReturn(List.of(seat1, seat2));
        when(seatLockService.getLockInfo(anyString(), anyString())).thenReturn(Optional.empty());
        when(seatLockService.acquireLocks(anyString(), anyList(), anyString(), anyString(), anyInt()))
                .thenReturn(2);
        when(bookingHelper.generateBookingNumber()).thenReturn("BKG-20260214-test1234");
        when(paymentGatewayClient.createOrder(any(BigDecimal.class), anyString()))
                .thenReturn(PAYMENT_ORDER_ID);
        when(paymentGatewayClient.getPaymentUrl(PAYMENT_ORDER_ID)).thenReturn(PAYMENT_URL);
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            if (b.getId() == null) b.setId(BOOKING_ID);
            return b;
        });
        when(bookingMapper.toResponse(any(), any(), anyList(), anyList(), any()))
                .thenReturn(dummyResponse);
    }

    // =========================================================================
    // 1. INITIATE BOOKING
    // =========================================================================

    @Nested
    @DisplayName("initiateBooking")
    class InitiateBooking {

        @Test
        @DisplayName("1. Happy path — books seats, creates payment order")
        void happyPath() {
            stubInitiateHappyPath();

            BookingResponse response = bookingService.initiateBooking(buildRequest());

            assertThat(response).isNotNull();
            assertThat(response.getBookingId()).isEqualTo(BOOKING_ID);

            // Verify lock acquisition with sorted seat IDs
            verify(seatLockService).acquireLocks(
                    eq(EVENT_ID), eq(List.of(SEAT_1_ID, SEAT_2_ID)),
                    eq(BOOKING_ID), eq(USER_ID), eq(600));

            // Verify payment order created
            verify(paymentGatewayClient).createOrder(eq(new BigDecimal("900.00")), anyString());

            // Verify event available seats atomically decremented
            verify(eventRepository).decrementAvailableSeats(EVENT_ID, 2);

            // Verify booking saved twice (INITIATED, then with paymentOrderId)
            verify(bookingRepository, times(2)).save(any(Booking.class));
        }

        @Test
        @DisplayName("2. User not found → USER_NOT_FOUND")
        void userNotFound() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> bookingService.initiateBooking(buildRequest()))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .satisfies(ex -> assertThat(((BookingException) ex).getErrorCode())
                            .isEqualTo(ErrorCode.USER_NOT_FOUND));
        }

        @Test
        @DisplayName("3. Event not found → EVENT_NOT_FOUND")
        void eventNotFound() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
            when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> bookingService.initiateBooking(buildRequest()))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .satisfies(ex -> assertThat(((BookingException) ex).getErrorCode())
                            .isEqualTo(ErrorCode.EVENT_NOT_FOUND));
        }

        @Test
        @DisplayName("4. Event in the past → validation throws")
        void pastEvent() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
            when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
            doThrow(new BookingException(ErrorCode.EVENT_SALE_NOT_OPEN))
                    .when(validationUtil).validateEventBookable(event);

            assertThatThrownBy(() -> bookingService.initiateBooking(buildRequest()))
                    .isInstanceOf(BookingException.class)
                    .satisfies(ex -> assertThat(((BookingException) ex).getErrorCode())
                            .isEqualTo(ErrorCode.EVENT_SALE_NOT_OPEN));
        }

        @Test
        @DisplayName("5. Seats don't exist → validation throws SEAT_NOT_FOUND")
        void seatsNotFound() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
            when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
            when(seatRepository.findByIdInAndEventId(anyList(), eq(EVENT_ID)))
                    .thenReturn(List.of(seat1)); // Only 1 of 2 found
            doThrow(new ResourceNotFoundException(ErrorCode.SEAT_NOT_FOUND))
                    .when(validationUtil).validateSeatsExist(anyList(), anyList());

            assertThatThrownBy(() -> bookingService.initiateBooking(buildRequest()))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .satisfies(ex -> assertThat(((BookingException) ex).getErrorCode())
                            .isEqualTo(ErrorCode.SEAT_NOT_FOUND));
        }

        @Test
        @DisplayName("6. Seats from wrong event → SEAT_NOT_FOUND")
        void seatsWrongEvent() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
            when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
            when(seatRepository.findByIdInAndEventId(anyList(), eq(EVENT_ID)))
                    .thenReturn(Collections.emptyList());
            doThrow(new ResourceNotFoundException(ErrorCode.SEAT_NOT_FOUND))
                    .when(validationUtil).validateSeatsExist(anyList(), anyList());

            assertThatThrownBy(() -> bookingService.initiateBooking(buildRequest()))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("7. Seat already RESERVED → SEAT_ALREADY_RESERVED")
        void seatReserved() {
            seat1.setStatus(SeatStatus.RESERVED);
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
            when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
            when(seatRepository.findByIdInAndEventId(anyList(), eq(EVENT_ID)))
                    .thenReturn(List.of(seat1, seat2));

            assertThatThrownBy(() -> bookingService.initiateBooking(buildRequest()))
                    .isInstanceOf(SeatNotAvailableException.class)
                    .satisfies(ex -> assertThat(((BookingException) ex).getErrorCode())
                            .isEqualTo(ErrorCode.SEAT_ALREADY_RESERVED));
        }

        @Test
        @DisplayName("8. Seat locked by different user → SEAT_HELD_BY_OTHER_USER")
        void seatLockedByOtherUser() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
            when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
            when(seatRepository.findByIdInAndEventId(anyList(), eq(EVENT_ID)))
                    .thenReturn(List.of(seat1, seat2));
            when(seatLockService.getLockInfo(EVENT_ID, SEAT_1_ID))
                    .thenReturn(Optional.of(new ISeatLockService.SeatLockInfo("other-user", "other-booking")));

            assertThatThrownBy(() -> bookingService.initiateBooking(buildRequest()))
                    .isInstanceOf(SeatNotAvailableException.class)
                    .satisfies(ex -> assertThat(((BookingException) ex).getErrorCode())
                            .isEqualTo(ErrorCode.SEAT_HELD_BY_OTHER_USER));
        }

        @Test
        @DisplayName("9. Same user retry — returns existing active booking")
        void sameUserRetry() {
            seat1.setStatus(SeatStatus.LOCKED);
            seat1.setBookingId(BOOKING_ID);
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
            when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
            when(seatRepository.findByIdInAndEventId(anyList(), eq(EVENT_ID)))
                    .thenReturn(List.of(seat1, seat2));
            when(seatLockService.getLockInfo(EVENT_ID, SEAT_1_ID))
                    .thenReturn(Optional.of(new ISeatLockService.SeatLockInfo(USER_ID, BOOKING_ID)));
            when(seatLockService.getLockInfo(EVENT_ID, SEAT_2_ID))
                    .thenReturn(Optional.empty());
            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(lockedBooking));
            when(bookingHelper.buildResponse(lockedBooking)).thenReturn(dummyResponse);

            BookingResponse response = bookingService.initiateBooking(buildRequest());

            assertThat(response).isNotNull();
            // Should NOT acquire new locks
            verify(seatLockService, never()).acquireLocks(any(), any(), any(), any(), anyInt());
        }

        @Test
        @DisplayName("10. Same user retry but booking expired — creates new booking")
        void sameUserRetryExpiredBooking() {
            Booking expiredBooking = Booking.builder()
                    .id("expired-booking").user(user).event(event)
                    .status(BookingStatus.EXPIRED).seatIds(new ArrayList<>(List.of(SEAT_1_ID)))
                    .tickets(new ArrayList<>()).build();

            seat1.setStatus(SeatStatus.LOCKED);
            seat1.setBookingId("expired-booking");
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
            when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
            when(seatRepository.findByIdInAndEventId(anyList(), eq(EVENT_ID)))
                    .thenReturn(List.of(seat1, seat2));
            when(seatLockService.getLockInfo(EVENT_ID, SEAT_1_ID))
                    .thenReturn(Optional.of(new ISeatLockService.SeatLockInfo(USER_ID, "expired-booking")));
            when(seatLockService.getLockInfo(EVENT_ID, SEAT_2_ID))
                    .thenReturn(Optional.empty());
            when(bookingRepository.findById("expired-booking")).thenReturn(Optional.of(expiredBooking));

            // Stub the rest of the happy path
            when(bookingHelper.generateBookingNumber()).thenReturn("BKG-20260214-test1234");
            when(seatLockService.acquireLocks(anyString(), anyList(), anyString(), anyString(), anyInt()))
                    .thenReturn(2);
            when(paymentGatewayClient.createOrder(any(), anyString())).thenReturn(PAYMENT_ORDER_ID);
            when(paymentGatewayClient.getPaymentUrl(anyString())).thenReturn(PAYMENT_URL);
            when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
                Booking b = inv.getArgument(0);
                if (b.getId() == null) b.setId("new-booking");
                return b;
            });
            when(bookingMapper.toResponse(any(), any(), anyList(), anyList(), anyString()))
                    .thenReturn(dummyResponse);

            bookingService.initiateBooking(buildRequest());

            // SHOULD acquire new locks (expired booking is not active)
            verify(seatLockService).acquireLocks(anyString(), anyList(), anyString(), anyString(), anyInt());
        }

        @Test
        @DisplayName("11. Stale DB lock — Redis expired, DB cleaned up")
        void staleDbLock() {
            seat1.setStatus(SeatStatus.LOCKED);
            seat1.setBookingId("old-booking");
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
            when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
            when(seatRepository.findByIdInAndEventId(anyList(), eq(EVENT_ID)))
                    .thenReturn(List.of(seat1, seat2));
            // No Redis lock → stale
            when(seatLockService.getLockInfo(EVENT_ID, SEAT_1_ID)).thenReturn(Optional.empty());
            when(seatLockService.getLockInfo(EVENT_ID, SEAT_2_ID)).thenReturn(Optional.empty());

            // Stub rest of happy path
            when(bookingHelper.generateBookingNumber()).thenReturn("BKG-20260214-test1234");
            when(seatLockService.acquireLocks(anyString(), anyList(), anyString(), anyString(), anyInt()))
                    .thenReturn(2);
            when(paymentGatewayClient.createOrder(any(), anyString())).thenReturn(PAYMENT_ORDER_ID);
            when(paymentGatewayClient.getPaymentUrl(anyString())).thenReturn(PAYMENT_URL);
            when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
                Booking b = inv.getArgument(0);
                if (b.getId() == null) b.setId(BOOKING_ID);
                return b;
            });
            when(bookingMapper.toResponse(any(), any(), anyList(), anyList(), anyString()))
                    .thenReturn(dummyResponse);

            bookingService.initiateBooking(buildRequest());

            // Stale lock should be released
            verify(seatLockService).releaseLocks(EVENT_ID, List.of(SEAT_1_ID), "old-booking");
            // Seat should be treated as available — booking proceeds
            verify(seatLockService).acquireLocks(anyString(), anyList(), anyString(), anyString(), anyInt());
        }

        @Test
        @DisplayName("12. acquireLocks fails → booking CANCELLED")
        void acquireLocksFails() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
            when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
            when(seatRepository.findByIdInAndEventId(anyList(), eq(EVENT_ID)))
                    .thenReturn(List.of(seat1, seat2));
            when(seatLockService.getLockInfo(anyString(), anyString())).thenReturn(Optional.empty());
            when(bookingHelper.generateBookingNumber()).thenReturn("BKG-20260214-test1234");
            when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
                Booking b = inv.getArgument(0);
                if (b.getId() == null) b.setId(BOOKING_ID);
                return b;
            });
            when(seatLockService.acquireLocks(anyString(), anyList(), anyString(), anyString(), anyInt()))
                    .thenThrow(new SeatNotAvailableException(ErrorCode.SEAT_HELD_BY_OTHER_USER));

            assertThatThrownBy(() -> bookingService.initiateBooking(buildRequest()))
                    .isInstanceOf(SeatNotAvailableException.class);

            // Booking should be saved as CANCELLED
            ArgumentCaptor<Booking> captor = ArgumentCaptor.forClass(Booking.class);
            verify(bookingRepository, atLeast(2)).save(captor.capture());
            Booking lastSaved = captor.getAllValues().get(captor.getAllValues().size() - 1);
            assertThat(lastSaved.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        }

        @Test
        @DisplayName("13. Payment order fails → locks released, booking CANCELLED")
        void paymentOrderFails() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
            when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
            when(seatRepository.findByIdInAndEventId(anyList(), eq(EVENT_ID)))
                    .thenReturn(List.of(seat1, seat2));
            when(seatLockService.getLockInfo(anyString(), anyString())).thenReturn(Optional.empty());
            when(bookingHelper.generateBookingNumber()).thenReturn("BKG-20260214-test1234");
            when(seatLockService.acquireLocks(anyString(), anyList(), anyString(), anyString(), anyInt()))
                    .thenReturn(2);
            when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
                Booking b = inv.getArgument(0);
                if (b.getId() == null) b.setId(BOOKING_ID);
                return b;
            });
            when(paymentGatewayClient.createOrder(any(), anyString()))
                    .thenThrow(new RuntimeException("Gateway unavailable"));

            assertThatThrownBy(() -> bookingService.initiateBooking(buildRequest()))
                    .isInstanceOf(BookingException.class)
                    .satisfies(ex -> assertThat(((BookingException) ex).getErrorCode())
                            .isEqualTo(ErrorCode.PAYMENT_ORDER_FAILED));

            // Locks should be released
            verify(seatLockService).releaseLocks(eq(EVENT_ID), anyList(), eq(BOOKING_ID));
            // Available seats atomically restored
            verify(eventRepository).incrementAvailableSeats(EVENT_ID, 2);
        }

        @Test
        @DisplayName("14. Seat IDs sorted for deadlock avoidance")
        void seatIdsSorted() {
            BookingRequest request = BookingRequest.builder()
                    .userId(USER_ID).eventId(EVENT_ID)
                    .seatIds(List.of(SEAT_2_ID, SEAT_1_ID)) // Reverse order
                    .build();
            stubInitiateHappyPath();

            bookingService.initiateBooking(request);

            // acquireLocks should receive sorted IDs
            verify(seatLockService).acquireLocks(
                    eq(EVENT_ID), eq(List.of(SEAT_1_ID, SEAT_2_ID)),
                    anyString(), eq(USER_ID), anyInt());
        }

        @Test
        @DisplayName("15. Total amount calculated from seat prices")
        void totalAmountFromSeatPrices() {
            seat1.setPrice(new BigDecimal("500.00"));
            seat2.setPrice(new BigDecimal("300.00"));
            stubInitiateHappyPath();

            bookingService.initiateBooking(buildRequest());

            verify(paymentGatewayClient).createOrder(eq(new BigDecimal("800.00")), anyString());
        }
    }

    // =========================================================================
    // 2. CONFIRM BOOKING
    // =========================================================================

    @Nested
    @DisplayName("confirmBooking")
    class ConfirmBooking {

        @Test
        @DisplayName("16. Happy path — LOCKED → CONFIRMED, tickets created")
        void happyPath() {
            when(bookingRepository.findByPaymentOrderId(PAYMENT_ORDER_ID))
                    .thenReturn(Optional.of(lockedBooking));
            when(seatRepository.findByIdIn(anyList())).thenReturn(List.of(seat1, seat2));
            when(seatRepository.confirmSeats(BOOKING_ID)).thenReturn(2);
            when(bookingHelper.generateTicketNumber()).thenReturn("TKT-20260214-test1234");
            when(ticketRepository.saveAll(anyList())).thenAnswer(inv -> {
                List<Ticket> ticketList = inv.getArgument(0);
                ticketList.forEach(t -> t.setId("ticket-" + t.getSeat().getId()));
                return ticketList;
            });
            when(bookingRepository.save(any(Booking.class))).thenReturn(lockedBooking);
            when(bookingMapper.toResponse(any(), any(), anyList(), anyList(), isNull()))
                    .thenReturn(dummyResponse);

            BookingResponse response = bookingService.confirmBooking(PAYMENT_ORDER_ID, PAYMENT_TXN_ID);

            assertThat(response).isNotNull();
            assertThat(lockedBooking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
            assertThat(lockedBooking.getPaymentTxnId()).isEqualTo(PAYMENT_TXN_ID);

            // Tickets batch-created
            verify(ticketRepository).saveAll(anyList());

            // Seats confirmed in DB
            verify(seatRepository).confirmSeats(BOOKING_ID);

            // Tickets added to booking's list
            assertThat(lockedBooking.getTickets()).hasSize(2);
        }

        @Test
        @DisplayName("17. Booking not found → BOOKING_NOT_FOUND")
        void bookingNotFound() {
            when(bookingRepository.findByPaymentOrderId(PAYMENT_ORDER_ID))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> bookingService.confirmBooking(PAYMENT_ORDER_ID, PAYMENT_TXN_ID))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("18. Booking EXPIRED → auto-refund initiated")
        void bookingExpired() {
            lockedBooking.setStatus(BookingStatus.EXPIRED);
            when(bookingRepository.findByPaymentOrderId(PAYMENT_ORDER_ID))
                    .thenReturn(Optional.of(lockedBooking));
            when(bookingRepository.save(any())).thenReturn(lockedBooking);

            assertThatThrownBy(() -> bookingService.confirmBooking(PAYMENT_ORDER_ID, PAYMENT_TXN_ID))
                    .isInstanceOf(BookingException.class)
                    .satisfies(ex -> assertThat(((BookingException) ex).getErrorCode())
                            .isEqualTo(ErrorCode.BOOKING_EXPIRED));

            // Refund initiated with full amount
            verify(paymentGatewayClient).initiateRefund(PAYMENT_TXN_ID, new BigDecimal("900.00"));
            // TxnId saved for audit
            assertThat(lockedBooking.getPaymentTxnId()).isEqualTo(PAYMENT_TXN_ID);
        }

        @Test
        @DisplayName("19. Booking CANCELLED → auto-refund initiated")
        void bookingCancelled() {
            lockedBooking.setStatus(BookingStatus.CANCELLED);
            when(bookingRepository.findByPaymentOrderId(PAYMENT_ORDER_ID))
                    .thenReturn(Optional.of(lockedBooking));
            when(bookingRepository.save(any())).thenReturn(lockedBooking);

            assertThatThrownBy(() -> bookingService.confirmBooking(PAYMENT_ORDER_ID, PAYMENT_TXN_ID))
                    .isInstanceOf(BookingException.class);

            verify(paymentGatewayClient).initiateRefund(PAYMENT_TXN_ID, new BigDecimal("900.00"));
        }

        @Test
        @DisplayName("20. Idempotent webhook retry (same txnId) → returns existing response, no refund")
        void idempotentWebhookRetry() {
            when(bookingRepository.findByPaymentOrderId(PAYMENT_ORDER_ID))
                    .thenReturn(Optional.of(confirmedBooking));
            when(bookingHelper.buildResponse(confirmedBooking)).thenReturn(dummyResponse);

            BookingResponse response = bookingService.confirmBooking(PAYMENT_ORDER_ID, PAYMENT_TXN_ID);

            assertThat(response).isNotNull();
            // Should NOT create tickets again
            verify(ticketRepository, never()).save(any());
            // Should NOT transition state
            verify(seatRepository, never()).confirmSeats(anyString());
            // Should NOT refund (same transaction, just a retry)
            verify(paymentGatewayClient, never()).initiateRefund(any(), any());
        }

        @Test
        @DisplayName("20b. Duplicate charge (different txnId) → refunds the duplicate payment")
        void duplicateChargeRefunded() {
            String duplicateTxnId = "txn-duplicate-002";
            when(bookingRepository.findByPaymentOrderId(PAYMENT_ORDER_ID))
                    .thenReturn(Optional.of(confirmedBooking));
            when(bookingHelper.buildResponse(confirmedBooking)).thenReturn(dummyResponse);

            BookingResponse response = bookingService.confirmBooking(PAYMENT_ORDER_ID, duplicateTxnId);

            assertThat(response).isNotNull();
            // Should NOT create tickets again
            verify(ticketRepository, never()).save(any());
            // Should NOT transition state
            verify(seatRepository, never()).confirmSeats(anyString());
            // SHOULD refund the duplicate charge
            verify(paymentGatewayClient).initiateRefund(duplicateTxnId, new BigDecimal("900.00"));
        }
    }

    // =========================================================================
    // 3. HANDLE PAYMENT FAILURE
    // =========================================================================

    @Nested
    @DisplayName("handlePaymentFailure")
    class HandlePaymentFailure {

        @Test
        @DisplayName("21. Happy path — seats released, booking CANCELLED")
        void happyPath() {
            when(bookingRepository.findByPaymentOrderId(PAYMENT_ORDER_ID))
                    .thenReturn(Optional.of(lockedBooking));
            when(seatRepository.findByIdIn(anyList())).thenReturn(List.of(seat1, seat2));
            when(seatLockService.releaseLocks(EVENT_ID, List.of(SEAT_1_ID, SEAT_2_ID), BOOKING_ID))
                    .thenReturn(2);
            when(bookingRepository.save(any())).thenReturn(lockedBooking);
            when(bookingMapper.toResponse(any(), any(), anyList(), anyList(), isNull()))
                    .thenReturn(dummyResponse);

            BookingResponse response = bookingService.handlePaymentFailure(PAYMENT_ORDER_ID);

            assertThat(response).isNotNull();
            assertThat(lockedBooking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
            verify(seatLockService).releaseLocks(EVENT_ID, List.of(SEAT_1_ID, SEAT_2_ID), BOOKING_ID);
            verify(eventRepository).incrementAvailableSeats(EVENT_ID, 2);
        }

        @Test
        @DisplayName("22. Booking not found → BOOKING_NOT_FOUND")
        void bookingNotFound() {
            when(bookingRepository.findByPaymentOrderId(PAYMENT_ORDER_ID))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> bookingService.handlePaymentFailure(PAYMENT_ORDER_ID))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("23. Booking already EXPIRED → no-op")
        void alreadyExpired() {
            lockedBooking.setStatus(BookingStatus.EXPIRED);
            when(bookingRepository.findByPaymentOrderId(PAYMENT_ORDER_ID))
                    .thenReturn(Optional.of(lockedBooking));
            when(bookingHelper.buildResponse(lockedBooking)).thenReturn(dummyResponse);

            BookingResponse response = bookingService.handlePaymentFailure(PAYMENT_ORDER_ID);

            assertThat(response).isNotNull();
            // Should NOT release locks (already released by expiry)
            verify(seatLockService, never()).releaseLocks(any(), any(), any());
        }

        @Test
        @DisplayName("24. Booking already CANCELLED → no-op")
        void alreadyCancelled() {
            lockedBooking.setStatus(BookingStatus.CANCELLED);
            when(bookingRepository.findByPaymentOrderId(PAYMENT_ORDER_ID))
                    .thenReturn(Optional.of(lockedBooking));
            when(bookingHelper.buildResponse(lockedBooking)).thenReturn(dummyResponse);

            BookingResponse response = bookingService.handlePaymentFailure(PAYMENT_ORDER_ID);

            assertThat(response).isNotNull();
            verify(seatLockService, never()).releaseLocks(any(), any(), any());
        }
    }

    // =========================================================================
    // 4. CANCEL BOOKING
    // =========================================================================

    @Nested
    @DisplayName("cancelBooking")
    @ExtendWith(MockitoExtension.class)
    class CancelBooking {

        @Mock private CancellationStrategy strategy;

        @Test
        @DisplayName("25. Cancel LOCKED booking — no refund, seats released")
        void cancelLocked() {
            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(lockedBooking));
            when(cancellationStrategyFactory.getStrategy(any())).thenReturn(strategy);
            when(strategy.getPolicyDescription()).thenReturn("No refund for unpaid bookings");
            when(seatLockService.releaseLocks(EVENT_ID, List.of(SEAT_1_ID, SEAT_2_ID), BOOKING_ID))
                    .thenReturn(2);

            CancellationResponse response = bookingService.cancelBooking(BOOKING_ID, USER_ID);

            assertThat(response.getStatus()).isEqualTo("CANCELLED");
            assertThat(response.getRefundAmount()).isEqualTo(BigDecimal.ZERO);
            verify(seatLockService).releaseLocks(EVENT_ID, List.of(SEAT_1_ID, SEAT_2_ID), BOOKING_ID);
            verify(paymentGatewayClient, never()).initiateRefund(any(), any());
        }

        @Test
        @DisplayName("26. Cancel CONFIRMED booking — full refund")
        void cancelConfirmedFullRefund() {
            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(confirmedBooking));
            when(cancellationStrategyFactory.getStrategy(any())).thenReturn(strategy);
            when(strategy.calculateRefund(new BigDecimal("900.00"))).thenReturn(new BigDecimal("900.00"));
            when(strategy.getPolicyDescription()).thenReturn("Full refund");
            when(seatLockService.releaseReservedLocks(EVENT_ID, List.of(SEAT_1_ID, SEAT_2_ID), BOOKING_ID))
                    .thenReturn(2);

            CancellationResponse response = bookingService.cancelBooking(BOOKING_ID, USER_ID);

            assertThat(response.getRefundAmount()).isEqualByComparingTo("900.00");
            verify(paymentGatewayClient).initiateRefund(PAYMENT_TXN_ID, new BigDecimal("900.00"));
            verify(seatLockService).releaseReservedLocks(EVENT_ID, List.of(SEAT_1_ID, SEAT_2_ID), BOOKING_ID);
        }

        @Test
        @DisplayName("27. Cancel CONFIRMED — partial refund")
        void cancelConfirmedPartialRefund() {
            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(confirmedBooking));
            when(cancellationStrategyFactory.getStrategy(any())).thenReturn(strategy);
            when(strategy.calculateRefund(new BigDecimal("900.00"))).thenReturn(new BigDecimal("450.00"));
            when(strategy.getPolicyDescription()).thenReturn("50% refund");
            when(seatLockService.releaseReservedLocks(any(), any(), any())).thenReturn(2);

            CancellationResponse response = bookingService.cancelBooking(BOOKING_ID, USER_ID);

            assertThat(response.getRefundAmount()).isEqualByComparingTo("450.00");
            verify(paymentGatewayClient).initiateRefund(PAYMENT_TXN_ID, new BigDecimal("450.00"));
        }

        @Test
        @DisplayName("28. Cancel CONFIRMED — no refund (close to event)")
        void cancelConfirmedNoRefund() {
            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(confirmedBooking));
            when(cancellationStrategyFactory.getStrategy(any())).thenReturn(strategy);
            when(strategy.calculateRefund(new BigDecimal("900.00"))).thenReturn(BigDecimal.ZERO);
            when(strategy.getPolicyDescription()).thenReturn("No refund");
            when(seatLockService.releaseReservedLocks(any(), any(), any())).thenReturn(2);

            CancellationResponse response = bookingService.cancelBooking(BOOKING_ID, USER_ID);

            assertThat(response.getRefundAmount()).isEqualByComparingTo("0");
            verify(paymentGatewayClient, never()).initiateRefund(any(), any());
        }

        @Test
        @DisplayName("29. Booking not found → BOOKING_NOT_FOUND")
        void bookingNotFound() {
            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> bookingService.cancelBooking(BOOKING_ID, USER_ID))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("30. Wrong user → BOOKING_OWNERSHIP_MISMATCH")
        void wrongUser() {
            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(lockedBooking));

            assertThatThrownBy(() -> bookingService.cancelBooking(BOOKING_ID, "other-user"))
                    .isInstanceOf(BookingException.class)
                    .satisfies(ex -> assertThat(((BookingException) ex).getErrorCode())
                            .isEqualTo(ErrorCode.BOOKING_OWNERSHIP_MISMATCH));
        }

        @Test
        @DisplayName("31. Cancel EXPIRED booking → fails BEFORE releasing seats")
        void cancelExpired() {
            lockedBooking.setStatus(BookingStatus.EXPIRED);
            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(lockedBooking));

            assertThatThrownBy(() -> bookingService.cancelBooking(BOOKING_ID, USER_ID))
                    .isInstanceOf(IllegalStateException.class);

            // Should NOT release locks or process refund (fail fast before side effects)
            verify(seatLockService, never()).releaseLocks(any(), any(), any());
            verify(paymentGatewayClient, never()).initiateRefund(any(), any());
        }

        @Test
        @DisplayName("32. Cancel already CANCELLED → fails BEFORE releasing seats")
        void cancelAlreadyCancelled() {
            lockedBooking.setStatus(BookingStatus.CANCELLED);
            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(lockedBooking));

            assertThatThrownBy(() -> bookingService.cancelBooking(BOOKING_ID, USER_ID))
                    .isInstanceOf(IllegalStateException.class);

            // Should NOT release locks or process refund (fail fast before side effects)
            verify(seatLockService, never()).releaseLocks(any(), any(), any());
            verify(paymentGatewayClient, never()).initiateRefund(any(), any());
        }
    }

    // =========================================================================
    // 5. EXPIRE BOOKINGS
    // =========================================================================

    @Nested
    @DisplayName("expireBookings")
    class ExpireBookings {

        @Test
        @DisplayName("33. Happy path — expired bookings delegated to helper")
        void happyPath() {
            when(bookingRepository.findByStatusAndBookingExpiryBefore(eq(BookingStatus.LOCKED), any()))
                    .thenReturn(List.of(lockedBooking));
            when(bookingRepository.findByStatusAndCreatedAtBefore(eq(BookingStatus.INITIATED), any()))
                    .thenReturn(Collections.emptyList());

            bookingService.expireBookings();

            // Delegated to helper (which runs in its own transaction)
            verify(bookingExpiryHelper).expireSingleBooking(lockedBooking.getId());
        }

        @Test
        @DisplayName("34. No expired bookings → no-op")
        void noExpiredBookings() {
            when(bookingRepository.findByStatusAndBookingExpiryBefore(eq(BookingStatus.LOCKED), any()))
                    .thenReturn(Collections.emptyList());
            when(bookingRepository.findByStatusAndCreatedAtBefore(eq(BookingStatus.INITIATED), any()))
                    .thenReturn(Collections.emptyList());

            bookingService.expireBookings();

            verify(bookingExpiryHelper, never()).expireSingleBooking(any());
        }

        @Test
        @DisplayName("35. One booking fails — others still processed")
        void oneFailsOthersContinue() {
            Booking booking2 = Booking.builder()
                    .id("booking-002").user(user).event(event)
                    .status(BookingStatus.LOCKED).seatIds(new ArrayList<>(List.of("seat-003")))
                    .bookingExpiry(LocalDateTime.now().minusMinutes(5))
                    .totalAmount(BigDecimal.TEN).numberOfSeats(1)
                    .tickets(new ArrayList<>())
                    .build();

            when(bookingRepository.findByStatusAndBookingExpiryBefore(eq(BookingStatus.LOCKED), any()))
                    .thenReturn(List.of(lockedBooking, booking2));
            when(bookingRepository.findByStatusAndCreatedAtBefore(eq(BookingStatus.INITIATED), any()))
                    .thenReturn(Collections.emptyList());
            // First booking throws
            doThrow(new RuntimeException("Redis down"))
                    .when(bookingExpiryHelper).expireSingleBooking(lockedBooking.getId());

            bookingService.expireBookings();

            // Second booking should still be processed
            verify(bookingExpiryHelper).expireSingleBooking(booking2.getId());
        }

        @Test
        @DisplayName("36. Orphaned INITIATED bookings cleaned up")
        void orphanedInitiatedBookings() {
            Booking orphan = Booking.builder()
                    .id("orphan-001").user(user).event(event)
                    .status(BookingStatus.INITIATED)
                    .seatIds(new ArrayList<>(List.of(SEAT_1_ID)))
                    .totalAmount(BigDecimal.TEN).numberOfSeats(1)
                    .tickets(new ArrayList<>())
                    .build();

            when(bookingRepository.findByStatusAndBookingExpiryBefore(eq(BookingStatus.LOCKED), any()))
                    .thenReturn(Collections.emptyList());
            when(bookingRepository.findByStatusAndCreatedAtBefore(eq(BookingStatus.INITIATED), any()))
                    .thenReturn(List.of(orphan));

            bookingService.expireBookings();

            verify(bookingExpiryHelper).cancelOrphanedBooking(orphan.getId());
        }
    }

    // =========================================================================
    // 6. QUERY BOOKINGS
    // =========================================================================

    @Nested
    @DisplayName("getBookingById / getUserBookings")
    class QueryBookings {

        @Test
        @DisplayName("37. Get booking by ID — found")
        void getBookingFound() {
            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(lockedBooking));
            when(bookingHelper.buildResponse(lockedBooking)).thenReturn(dummyResponse);

            BookingResponse response = bookingService.getBookingById(BOOKING_ID);

            assertThat(response).isNotNull();
        }

        @Test
        @DisplayName("38. Get booking by ID — not found")
        void getBookingNotFound() {
            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> bookingService.getBookingById(BOOKING_ID))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("39. Get user bookings — returns list")
        void getUserBookings() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
            when(bookingRepository.findByUserIdOrderByCreatedAtDesc(USER_ID))
                    .thenReturn(List.of(lockedBooking));
            when(bookingHelper.buildResponse(lockedBooking)).thenReturn(dummyResponse);

            List<BookingResponse> responses = bookingService.getUserBookings(USER_ID);

            assertThat(responses).hasSize(1);
        }

        @Test
        @DisplayName("40. Get user bookings — user not found")
        void getUserBookingsUserNotFound() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> bookingService.getUserBookings(USER_ID))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("41. Get user bookings — empty list")
        void getUserBookingsEmpty() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
            when(bookingRepository.findByUserIdOrderByCreatedAtDesc(USER_ID))
                    .thenReturn(Collections.emptyList());

            List<BookingResponse> responses = bookingService.getUserBookings(USER_ID);

            assertThat(responses).isEmpty();
        }
    }
}
