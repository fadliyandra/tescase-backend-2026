package com.parkease.api.controller;

import com.parkease.api.dto.response.AvailableSlotResponse;
import com.parkease.domain.DomainGuard;
import com.parkease.domain.VehicleType;
import com.parkease.service.ReservationService;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/v1/lots")
@Validated
public class LotAvailabilityController {
    private final ReservationService reservationService;

    public LotAvailabilityController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @GetMapping("/{lotId}/availability")
    public ResponseEntity<List<AvailableSlotResponse>> getAvailability(
            @PathVariable
            @Pattern(regexp = "^LOT-[A-Z0-9]{3,8}$", message = "lotId must match pattern LOT-[A-Z0-9]{3,8}")
            String lotId,
            @RequestParam @NotNull VehicleType vehicleType,
            @RequestParam @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
            @RequestParam @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime
    ) {
        DomainGuard.requireValidTimeWindow(startTime, endTime);

        List<AvailableSlotResponse> slots = reservationService
                .findAvailableSlots(lotId, vehicleType, startTime, endTime)
                .stream()
                .map(slot -> new AvailableSlotResponse(
                        lotId,
                        slot.getSlotId(),
                        slot.getFloorLevel(),
                        slot.getVehicleType(),
                        slot.getStatus()
                ))
                .toList();

        return ResponseEntity.ok(slots);
    }
}
