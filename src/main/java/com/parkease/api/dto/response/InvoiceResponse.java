package com.parkease.api.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.parkease.domain.entity.ParkingInvoice;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record InvoiceResponse(
        String invoiceId,
        String reservationId,
        String customerId,
        long billedDurationMinutes,
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        BigDecimal baseAmount,
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        BigDecimal overnightSurchargeApplied,
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        BigDecimal discountAmount,
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        BigDecimal totalAmount,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime generatedAt
) {
        public static InvoiceResponse from(ParkingInvoice invoice) {
                return new InvoiceResponse(
                        invoice.getInvoiceId(),
                        invoice.getReservationId(),
                        invoice.getCustomerId(),
                        invoice.getBilledDurationMinutes(),
                        invoice.getBaseAmount(),
                        invoice.getOvernightSurchargeApplied(),
                        invoice.getDiscountAmount(),
                        invoice.getTotalAmount(),
                        invoice.getGeneratedAt()
                );
        }
}
