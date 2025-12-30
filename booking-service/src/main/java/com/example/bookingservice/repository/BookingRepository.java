package com.example.bookingservice.repository;

import com.example.bookingservice.entity.Booking;
import com.example.bookingservice.entity.BookingStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    List<Booking> findByUserUsernameOrderByCreatedAtDesc(String username);

    Optional<Booking> findByIdAndUserUsername(Long id, String username);

    Optional<Booking> findByRequestId(String requestId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :id")
    Optional<Booking> findWithLockById(@Param("id") Long id);

    @Query("select count(b) > 0 from Booking b where b.roomId = :roomId and b.status = :status and b.endDate >= :startDate and b.startDate <= :endDate")
    boolean existsActiveBooking(@Param("roomId") Long roomId,
                                @Param("status") BookingStatus status,
                                @Param("startDate") java.time.LocalDate startDate,
                                @Param("endDate") java.time.LocalDate endDate);
}
