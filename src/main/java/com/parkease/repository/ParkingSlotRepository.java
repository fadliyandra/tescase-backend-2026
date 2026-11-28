package com.parkease.repository;

import com.parkease.domain.SlotStatus;
import com.parkease.domain.VehicleType;
import com.parkease.domain.entity.ParkingSlot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

import java.util.List;

public interface ParkingSlotRepository extends JpaRepository<ParkingSlot, Long> {
    @Query("""
            SELECT s FROM ParkingSlot s
            WHERE s.lot.lotId = :lotId
              AND s.vehicleType = :vehicleType
              AND s.status <> :excludedStatus
            ORDER BY s.floorLevel ASC, s.slotId ASC
            """)
    List<ParkingSlot> findCandidateSlotsOrdered(
            @Param("lotId") String lotId,
            @Param("vehicleType") VehicleType vehicleType,
            @Param("excludedStatus") SlotStatus excludedStatus
    );

    Optional<ParkingSlot> findByLot_LotIdAndSlotId(String lotId, String slotId);
}
