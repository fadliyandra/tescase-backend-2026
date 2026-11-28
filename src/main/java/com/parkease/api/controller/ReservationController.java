package com.parkease.api.controller;


import com.parkease.api.dto.request.CancelReservationRequest;
import com.parkease.api.dto.request.CheckInRequest;
import com.parkease.api.dto.request.CheckOutRequest;
import com.parkease.api.dto.request.ExtendReservationRequest;
import com.parkease.api.dto.request.ReservationRequest;
import com.parkease.api.dto.response.CheckOutResponse;
import com.parkease.api.dto.response.InvoiceResponse;
import com.parkease.api.dto.response.ReservationResponse;
import com.parkease.domain.entity.ParkingInvoice;
import com.parkease.domain.entity.Reservation;
import com.parkease.service.ReservationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.net.URI;

@RestController
@RequestMapping("/api/v1/reservations")
@RequiredArgsConstructor
public class ReservationController {

    private final ReservationService reservationService;
    @PostMapping
    public ResponseEntity<ReservationResponse> createReservation(@Valid @RequestBody ReservationRequest request) {
        Reservation created = reservationService.createReservation(request);
        int floorLevel = reservationService.getSlotFloorLevel(created.getLotId(), created.getSlotId());
        ReservationResponse body = ReservationResponse.from(created, floorLevel);

        return ResponseEntity
                .created(URI.create("/api/v1/reservations/" + created.getReservationId()))
                .body(body);
    }

    @PostMapping("/{reservationId}/check-in")
    public ResponseEntity<ReservationResponse> checkIn(
            @PathVariable String reservationId,
            @Valid @RequestBody CheckInRequest request
    ) {
        Reservation updated = reservationService.checkIn(reservationId, request.actualStartTime());
        int floorLevel = reservationService.getSlotFloorLevel(updated.getLotId(), updated.getSlotId());
        return ResponseEntity.ok(ReservationResponse.from(updated, floorLevel));
    }

    @PostMapping("/{reservationId}/check-out")
    public ResponseEntity<CheckOutResponse> checkOut(
            @PathVariable String reservationId,
            @Valid @RequestBody CheckOutRequest request
    ) {
        Reservation updated = reservationService.checkOut(reservationId, request.actualEndTime());
        int floorLevel = reservationService.getSlotFloorLevel(updated.getLotId(), updated.getSlotId());
        ParkingInvoice invoice = reservationService.getInvoiceByReservationId(updated.getReservationId());

        return ResponseEntity.ok(new CheckOutResponse(
                ReservationResponse.from(updated, floorLevel),
                InvoiceResponse.from(invoice)
        ));
    }

    @DeleteMapping("/{reservationId}")
    public ResponseEntity<ReservationResponse> cancelReservation(
            @PathVariable String reservationId,
            @Valid @RequestBody(required = false) CancelReservationRequest request
    ) {
        String reason = request != null ? request.reason() : null;
        Reservation cancelled = reservationService.cancelReservation(reservationId, reason);
        int floorLevel = reservationService.getSlotFloorLevel(cancelled.getLotId(), cancelled.getSlotId());
        return ResponseEntity.ok(ReservationResponse.from(cancelled, floorLevel));
    }

    @PutMapping("/{reservationId}/extend")
    public ResponseEntity<ReservationResponse> extendReservation(
            @PathVariable String reservationId,
            @Valid @RequestBody ExtendReservationRequest request
    ) {
        Reservation extended = reservationService.extendReservation(reservationId, request.newEndTime());
        int floorLevel = reservationService.getSlotFloorLevel(extended.getLotId(), extended.getSlotId());
        return ResponseEntity.ok(ReservationResponse.from(extended, floorLevel));
    }

}
