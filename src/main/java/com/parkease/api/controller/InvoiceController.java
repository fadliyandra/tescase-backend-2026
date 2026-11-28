package com.parkease.api.controller;


import com.parkease.api.dto.response.InvoiceResponse;
import com.parkease.domain.entity.ParkingInvoice;
import com.parkease.service.ReservationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/invoices")
@RequiredArgsConstructor
public class InvoiceController {

    private final ReservationService reservationService;
    @GetMapping("/{reservationId}")
    public ResponseEntity<InvoiceResponse> getInvoice(@PathVariable String reservationId) {
        ParkingInvoice invoice = reservationService.getInvoiceByReservationId(reservationId);
        return ResponseEntity.ok(InvoiceResponse.from(invoice));
    }


}
