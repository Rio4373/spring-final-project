package com.example.bookingservice.service;

import com.example.bookingservice.client.HotelClient;
import com.example.bookingservice.dto.*;
import com.example.bookingservice.entity.Booking;
import com.example.bookingservice.entity.BookingStatus;
import com.example.bookingservice.entity.User;
import com.example.bookingservice.exception.ConflictException;
import com.example.bookingservice.exception.NotFoundException;
import com.example.bookingservice.repository.BookingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);

    private final BookingRepository bookingRepository;
    private final UserService userService;
    private final HotelClient hotelClient;

    public BookingService(BookingRepository bookingRepository, UserService userService, HotelClient hotelClient) {
        this.bookingRepository = bookingRepository;
        this.userService = userService;
        this.hotelClient = hotelClient;
    }

    @Transactional(noRollbackFor = ConflictException.class)
    public BookingResponse createBooking(BookingRequest request, String username) {
        validateDates(request.startDate(), request.endDate());
        String requestId = (request.requestId() != null && !request.requestId().isBlank()) ? request.requestId() : UUID.randomUUID().toString();
        Optional<Booking> existing = bookingRepository.findByRequestId(requestId);
        if (existing.isPresent()) {
            return toDto(existing.get());
        }

        User user = userService.getByUsername(username);
        Long roomId = resolveRoomId(request);

        if (bookingRepository.existsActiveBooking(roomId, BookingStatus.CONFIRMED, request.startDate(), request.endDate())) {
            throw new ConflictException("Room is already booked for these dates");
        }

        Booking booking = new Booking();
        booking.setUser(user);
        booking.setRoomId(roomId);
        booking.setStartDate(request.startDate());
        booking.setEndDate(request.endDate());
        booking.setStatus(BookingStatus.PENDING);
        booking.setRequestId(requestId);
        bookingRepository.save(booking);

        String correlationId = booking.getId().toString();
        try {
            AvailabilityResponse confirmation = hotelClient.confirmAvailability(roomId,
                    new AvailabilityRequest(requestId, correlationId, booking.getStartDate(), booking.getEndDate()),
                    correlationId);
            if (confirmation == null || confirmation.status() == null || !confirmation.status().equalsIgnoreCase("HELD")) {
                booking.setStatus(BookingStatus.CANCELLED);
                bookingRepository.saveAndFlush(booking);
                hotelClient.release(roomId, new AvailabilityRequest(requestId, correlationId, booking.getStartDate(), booking.getEndDate()), correlationId);
                throw new ConflictException("Room was not confirmed");
            }
            booking.setStatus(BookingStatus.CONFIRMED);
            bookingRepository.save(booking);
            log.info("[{}] Booking confirmed for room {}", correlationId, roomId);
        } catch (HttpStatusCodeException ex) {
            log.error("[{}] Hotel service responded with status {}", correlationId, ex.getStatusCode());
            booking.setStatus(BookingStatus.CANCELLED);
            bookingRepository.save(booking);
            hotelClient.release(roomId, new AvailabilityRequest(requestId, correlationId, booking.getStartDate(), booking.getEndDate()), correlationId);
            throw new ConflictException("Unable to confirm booking: " + ex.getStatusCode());
        } catch (RestClientException ex) {
            log.error("[{}] Error confirming booking: {}", correlationId, ex.getMessage());
            booking.setStatus(BookingStatus.CANCELLED);
            bookingRepository.save(booking);
            hotelClient.release(roomId, new AvailabilityRequest(requestId, correlationId, booking.getStartDate(), booking.getEndDate()), correlationId);
            throw new ConflictException("Hotel service unavailable");
        }
        return toDto(booking);
    }

    public BookingResponse getBooking(Long id, String username) {
        Booking booking = findByIdForUser(id, username);
        return toDto(booking);
    }

    public List<BookingResponse> listBookings(String username) {
        if (isAdmin()) {
            return bookingRepository.findAll().stream().sorted(Comparator.comparing(Booking::getCreatedAt).reversed())
                    .map(this::toDto).toList();
        }
        return bookingRepository.findByUserUsernameOrderByCreatedAtDesc(username).stream().map(this::toDto).toList();
    }

    @Transactional
    public BookingResponse cancel(Long id, String username) {
        Booking booking = findByIdForUser(id, username);
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            return toDto(booking);
        }
        booking.setStatus(BookingStatus.CANCELLED);
        bookingRepository.save(booking);
        String correlationId = booking.getId().toString();
        hotelClient.release(booking.getRoomId(),
                new AvailabilityRequest(booking.getRequestId(), correlationId, booking.getStartDate(), booking.getEndDate()),
                correlationId);
        log.info("[{}] Booking cancelled", correlationId);
        return toDto(booking);
    }

    private Booking findByIdForUser(Long id, String username) {
        if (isAdmin()) {
            return bookingRepository.findById(id).orElseThrow(() -> new NotFoundException("Booking not found"));
        }
        return bookingRepository.findByIdAndUserUsername(id, username)
                .orElseThrow(() -> new NotFoundException("Booking not found"));
    }

    private Long resolveRoomId(BookingRequest request) {
        if (request.autoSelect()) {
            List<RoomDto> rooms = hotelClient.recommend(request.startDate(), request.endDate());
            if (rooms.isEmpty()) {
                throw new ConflictException("No rooms available for selected dates");
            }
            return rooms.get(0).id();
        }
        if (request.roomId() == null) {
            throw new ConflictException("roomId is required when autoSelect=false");
        }
        return request.roomId();
    }

    private void validateDates(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) {
            throw new ConflictException("Start and end date are required");
        }
        if (startDate.isAfter(endDate)) {
            throw new ConflictException("Start date must be before end date");
        }
    }

    private BookingResponse toDto(Booking booking) {
        return new BookingResponse(booking.getId(), booking.getRoomId(), booking.getStartDate(), booking.getEndDate(),
                booking.getStatus(), booking.getCreatedAt(), booking.getRequestId());
    }

    private boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(auth -> auth.equals("ROLE_ADMIN"));
    }
}
