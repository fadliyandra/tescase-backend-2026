package com.parkease.api.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.parkease.domain.ReservationStatus;
import com.parkease.domain.VehicleType;
import com.parkease.domain.entity.Reservation;

import java.time.LocalDateTime;

public record ReservationResponse(
        String reservationId,
        String lotId,
        String slotId,
        int floorLevel,
        VehicleType vehicleType,
        String licensePlate,
        String customerId,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime plannedStartTime,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime plannedEndTime,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime actualStartTime,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime actualEndTime,
        ReservationStatus status,
        boolean lateCancellation
) {
        public static ReservationResponse from(Reservation reservation, int floorLevel) {
                return new ReservationResponse(
                        reservation.getReservationId(),
                        reservation.getLotId(),
                        reservation.getSlotId(),
                        floorLevel,
                        reservation.getVehicleType(),
                        reservation.getLicensePlate(),
                        reservation.getCustomerId(),
                        reservation.getPlannedStartTime(),
                        reservation.getPlannedEndTime(),
                        reservation.getActualStartTime(),
                        reservation.getActualEndTime(),
                        reservation.getStatus(),
                        reservation.isLateCancellation()
                );
        }
}
