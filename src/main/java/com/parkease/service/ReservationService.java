package com.parkease.service;

import com.parkease.api.dto.request.ReservationRequest;
import com.parkease.domain.VehicleType;
import com.parkease.domain.entity.OperatingHours;
import com.parkease.domain.entity.ParkingInvoice;
import com.parkease.domain.entity.ParkingSlot;
import com.parkease.domain.entity.Reservation;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ReservationService {
    Optional<ParkingSlot> findAvailableSlot(
            String lotId,
            VehicleType vehicleType,
            LocalDateTime startTime,
            LocalDateTime endTime
    );

    List<ParkingSlot> findAvailableSlots(
            String lotId,
            VehicleType vehicleType,
            LocalDateTime startTime,
            LocalDateTime endTime
    );

    int getSlotFloorLevel(String lotId, String slotId);

    ParkingInvoice getInvoiceByReservationId(String reservationId);

    Reservation createReservation(ReservationRequest request);

    Reservation checkIn(String reservationId, LocalDateTime actualStartTime);

    Reservation checkOut(String reservationId, LocalDateTime actualEndTime);

    Reservation cancelReservation(String reservationId, String reason);

    Reservation extendReservation(String reservationId, LocalDateTime newEndTime);

    boolean isWithinOperatingHours(
            OperatingHours operatingHours,
            LocalDateTime start,
            LocalDateTime end
    );

    boolean isOverlapping(
            LocalDateTime existingStart,
            LocalDateTime existingEnd,
            LocalDateTime newStart,
            LocalDateTime newEnd
    );
}
