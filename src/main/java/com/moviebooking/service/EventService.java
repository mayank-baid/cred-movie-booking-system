package com.moviebooking.service;

import com.moviebooking.dto.EventResponse;
import com.moviebooking.dto.SeatResponse;
import com.moviebooking.exception.ErrorCode;
import com.moviebooking.exception.ResourceNotFoundException;
import com.moviebooking.mapper.EventMapper;
import com.moviebooking.model.Event;
import com.moviebooking.model.Seat;
import com.moviebooking.model.enums.SeatStatus;
import com.moviebooking.repository.EventRepository;
import com.moviebooking.repository.SeatRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class EventService implements IEventService {

    private final EventRepository eventRepository;
    private final SeatRepository seatRepository;
    private final ISeatLockService seatLockService;
    private final EventMapper eventMapper;

    @Override
    public List<EventResponse> getUpcomingEvents() {
        List<Event> events = eventRepository.findByDateTimeAfterOrderByDateTimeAsc(LocalDateTime.now());
        return eventMapper.toResponseList(events);
    }

    @Override
    public EventResponse getEventById(String eventId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EVENT_NOT_FOUND));
        return eventMapper.toResponse(event);
    }

    @Override
    public List<SeatResponse> getAvailableSeats(String eventId) {
        // Reuse getAllSeats (which applies lazy expiry) and filter to AVAILABLE only
        return getAllSeats(eventId).stream()
                .filter(s -> SeatStatus.AVAILABLE.name().equals(s.getStatus()))
                .toList();
    }

    @Override
    public List<SeatResponse> getAllSeats(String eventId) {
        eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EVENT_NOT_FOUND));
        List<Seat> seats = seatRepository.findByEventId(eventId);

        // Map to DTOs FIRST, then adjust display status on the DTO (never mutate JPA entities).
        // If a seat is LOCKED in DB but Redis TTL has expired, show as AVAILABLE in the response.
        // Actual DB cleanup happens lazily during booking attempts or the scheduled expiry job.
        return seats.stream().map(seat -> {
            String displayStatus = seat.getStatus().name();
            if (seat.getStatus() == SeatStatus.LOCKED
                    && seatLockService.getLockInfo(eventId, seat.getId()).isEmpty()) {
                displayStatus = SeatStatus.AVAILABLE.name();
            }
            return SeatResponse.builder()
                    .seatId(seat.getId())
                    .seatNumber(seat.getSeatNumber())
                    .status(displayStatus)
                    .price(seat.getPrice())
                    .build();
        }).toList();
    }
}
