package com.parkease.repository;


import com.parkease.domain.ReservationStatus;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import com.parkease.domain.entity.Reservation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationRepository extends JpaRepository<Reservation, String> {
    @Query("""
            SELECT r FROM Reservation r
            WHERE r.lotId = :lotId
              AND r.slotId = :slotId
              AND r.status IN :statuses
              AND r.plannedStartTime < :endTime
              AND r.plannedEndTime > :startTime
            """)
    List<Reservation> findOverlappingReservations(
            @Param("lotId") String lotId,
            @Param("slotId") String slotId,
            @Param("statuses") Collection<ReservationStatus> statuses,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime
    );

    @Query("""
            SELECT r FROM Reservation r
            WHERE r.lotId = :lotId
              AND r.slotId = :slotId
              AND r.reservationId <> :excludeReservationId
              AND r.status IN :statuses
              AND r.plannedStartTime < :endTime
              AND r.plannedEndTime > :startTime
            """)
    List<Reservation> findOverlappingReservationsExcluding(
            @Param("lotId") String lotId,
            @Param("slotId") String slotId,
            @Param("excludeReservationId") String excludeReservationId,
            @Param("statuses") Collection<ReservationStatus> statuses,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime
    );

    List<Reservation> findByLotIdAndSlotId(String lotId, String slotId);
}
