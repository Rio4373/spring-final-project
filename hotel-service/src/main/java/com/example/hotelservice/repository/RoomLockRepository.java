package com.example.hotelservice.repository;

import com.example.hotelservice.entity.LockStatus;
import com.example.hotelservice.entity.RoomLock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface RoomLockRepository extends JpaRepository<RoomLock, Long> {
    Optional<RoomLock> findByRequestId(String requestId);

    @Query("select case when count(l) > 0 then true else false end from RoomLock l " +
            "where l.room.id = :roomId and l.status = 'HELD' " +
            "and l.endDate >= :startDate and l.startDate <= :endDate")
    boolean existsActiveLock(@Param("roomId") Long roomId,
                             @Param("startDate") LocalDate startDate,
                             @Param("endDate") LocalDate endDate);

    @Query("select distinct l.room.id from RoomLock l where l.status = 'HELD' " +
            "and l.endDate >= :startDate and l.startDate <= :endDate")
    List<Long> findLockedRoomIds(@Param("startDate") LocalDate startDate,
                                 @Param("endDate") LocalDate endDate);
}
