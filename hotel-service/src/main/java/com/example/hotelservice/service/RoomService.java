package com.example.hotelservice.service;

import com.example.hotelservice.dto.AvailabilityRequest;
import com.example.hotelservice.dto.AvailabilityResponse;
import com.example.hotelservice.dto.RoomRequest;
import com.example.hotelservice.dto.RoomResponse;
import com.example.hotelservice.entity.Hotel;
import com.example.hotelservice.entity.LockStatus;
import com.example.hotelservice.entity.Room;
import com.example.hotelservice.entity.RoomLock;
import com.example.hotelservice.exception.ConflictException;
import com.example.hotelservice.exception.NotFoundException;
import com.example.hotelservice.repository.RoomLockRepository;
import com.example.hotelservice.repository.RoomRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional
public class RoomService {

    private static final Logger log = LoggerFactory.getLogger(RoomService.class);

    private final RoomRepository roomRepository;
    private final RoomLockRepository roomLockRepository;
    private final HotelManagementService hotelManagementService;

    public RoomService(RoomRepository roomRepository, RoomLockRepository roomLockRepository, HotelManagementService hotelManagementService) {
        this.roomRepository = roomRepository;
        this.roomLockRepository = roomLockRepository;
        this.hotelManagementService = hotelManagementService;
    }

    public RoomResponse createRoom(RoomRequest request) {
        Hotel hotel = hotelManagementService.findById(request.hotelId());
        Room room = new Room();
        room.setHotel(hotel);
        room.setNumber(request.number());
        room.setAvailable(request.available());
        room.setTimesBooked(0);
        roomRepository.save(room);
        return toDto(room);
    }

    @Transactional(readOnly = true)
    public List<RoomResponse> listAvailable(LocalDate startDate, LocalDate endDate) {
        validateDates(startDate, endDate);
        Set<Long> locked = lockedRooms(startDate, endDate);
        return roomRepository.findByAvailableTrue().stream()
                .filter(room -> !locked.contains(room.getId()))
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RoomResponse> recommend(LocalDate startDate, LocalDate endDate) {
        validateDates(startDate, endDate);
        Set<Long> locked = lockedRooms(startDate, endDate);
        return roomRepository.findByAvailableTrueOrderByTimesBookedAscIdAsc().stream()
                .filter(room -> !locked.contains(room.getId()))
                .map(this::toDto)
                .toList();
    }

    public AvailabilityResponse confirmAvailability(Long roomId, AvailabilityRequest request) {
        validateDates(request.startDate(), request.endDate());
        Room room = roomRepository.findWithLockById(roomId)
                .orElseThrow(() -> new NotFoundException("Room not found"));
        if (!room.isAvailable()) {
            throw new ConflictException("Room is not operational");
        }

        RoomLock existing = roomLockRepository.findByRequestId(request.requestId()).orElse(null);
        if (existing != null) {
            if (existing.getStatus() == LockStatus.HELD) {
                log.info("[{}] Idempotent confirmation for room {}", request.bookingId(), roomId);
                return new AvailabilityResponse(roomId, "HELD", "Already confirmed");
            }
            if (existing.getStatus() == LockStatus.RELEASED) {
                return new AvailabilityResponse(roomId, "RELEASED", "Lock already released for request");
            }
        }

        if (roomLockRepository.existsActiveLock(roomId, request.startDate(), request.endDate())) {
            throw new ConflictException("Room is already locked for requested dates");
        }

        RoomLock lock = new RoomLock();
        lock.setRoom(room);
        lock.setRequestId(request.requestId());
        lock.setBookingId(request.bookingId());
        lock.setStartDate(request.startDate());
        lock.setEndDate(request.endDate());
        lock.setStatus(LockStatus.HELD);
        lock.setCreatedAt(OffsetDateTime.now());
        roomLockRepository.save(lock);

        room.setTimesBooked(room.getTimesBooked() + 1);
        roomRepository.save(room);
        log.info("[{}] Room {} locked from {} to {}", request.bookingId(), roomId, request.startDate(), request.endDate());
        return new AvailabilityResponse(roomId, "HELD", "Availability confirmed and slot locked");
    }

    public AvailabilityResponse release(Long roomId, AvailabilityRequest request) {
        Room room = roomRepository.findWithLockById(roomId)
                .orElseThrow(() -> new NotFoundException("Room not found"));
        RoomLock lock = roomLockRepository.findByRequestId(request.requestId()).orElse(null);
        if (lock == null) {
            return new AvailabilityResponse(roomId, "NOT_FOUND", "No lock found for request");
        }
        if (lock.getStatus() == LockStatus.RELEASED) {
            return new AvailabilityResponse(roomId, "RELEASED", "Lock already released");
        }
        lock.setStatus(LockStatus.RELEASED);
        roomLockRepository.save(lock);
        if (room.getTimesBooked() > 0) {
            room.setTimesBooked(room.getTimesBooked() - 1);
            roomRepository.save(room);
        }
        log.info("[{}] Released lock for room {}", request.bookingId(), roomId);
        return new AvailabilityResponse(roomId, "RELEASED", "Lock released");
    }

    private void validateDates(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) {
            throw new ConflictException("Start and end dates are required");
        }
        if (startDate.isAfter(endDate)) {
            throw new ConflictException("Start date must be before end date");
        }
    }

    private Set<Long> lockedRooms(LocalDate startDate, LocalDate endDate) {
        return roomLockRepository.findLockedRoomIds(startDate, endDate).stream().collect(Collectors.toSet());
    }

    private RoomResponse toDto(Room room) {
        Long hotelId = room.getHotel() != null ? room.getHotel().getId() : null;
        return new RoomResponse(room.getId(), hotelId, room.getNumber(), room.isAvailable(), room.getTimesBooked());
    }
}
