package com.parkease.service;

import com.parkease.api.dto.ReservationRequest;
import com.parkease.domain.VehicleType;
import com.parkease.domain.entity.OperatingHours;
import com.parkease.domain.entity.ParkingSlot;
import com.parkease.domain.entity.Reservation;

import java.time.LocalDateTime;
import java.util.Optional;

public interface ReservationService {
    Optional<ParkingSlot> findAvailableSlot(
            String lotId,
            VehicleType vehicleType,
            LocalDateTime startTime,
            LocalDateTime endTime
    );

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
