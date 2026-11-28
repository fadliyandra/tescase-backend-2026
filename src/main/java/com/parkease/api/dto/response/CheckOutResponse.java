package com.parkease.api.dto.response;

public record CheckOutResponse(
        ReservationResponse reservation,
        InvoiceResponse invoice
) {
}
