package com.parkease.service;

import com.parkease.domain.entity.ParkingInvoice;
import com.parkease.domain.entity.RateCard;
import com.parkease.domain.entity.Reservation;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public interface BillingService {
    ParkingInvoice generateInvoice(Reservation reservation, RateCard rateCard);

    BigDecimal calculateAmount(LocalDateTime actualStart, LocalDateTime actualEnd, RateCard rateCard);
}
