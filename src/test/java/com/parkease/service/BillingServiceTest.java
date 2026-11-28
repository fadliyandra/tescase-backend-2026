package com.parkease.service;

import com.parkease.domain.ReservationStatus;
import com.parkease.domain.VehicleType;
import com.parkease.domain.entity.ParkingInvoice;
import com.parkease.domain.entity.RateCard;
import com.parkease.domain.entity.Reservation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class BillingServiceTest {

    private BillingService billingService;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(Instant.parse("2024-03-16T10:00:00Z"), ZoneOffset.UTC);
        billingService = new BillingServiceImpl(fixedClock);
    }

    @Test
    void caseA_standardHourlyBillingCar_noCapNoOvernight() {
        RateCard carRate = buildRateCard(
                VehicleType.CAR,
                "5000.00",
                "50000.00",
                "20000.00",
                15
        );

        LocalDateTime start = LocalDateTime.of(2024, 3, 15, 9, 0);
        LocalDateTime end = LocalDateTime.of(2024, 3, 15, 12, 45);

        BigDecimal total = billingService.calculateAmount(start, end, carRate);

        assertEquals(new BigDecimal("17500.00"), total);
    }

    @Test
    void caseB_dailyCapAppliedTruck_singleMidnightCrossing() {
        RateCard truckRate = buildRateCard(
                VehicleType.TRUCK,
                "15000.00",
                "120000.00",
                "30000.00",
                15
        );

        LocalDateTime start = LocalDateTime.of(2024, 3, 15, 7, 0);
        LocalDateTime end = LocalDateTime.of(2024, 3, 16, 9, 0);

        BigDecimal total = billingService.calculateAmount(start, end, truckRate);

        assertEquals(new BigDecimal("270000.00"), total);
    }

    @Test
    void caseC_gracePeriodCoversEntireStayMotorcycle_returnsZero() {
        RateCard motorcycleRate = buildRateCard(
                VehicleType.MOTORCYCLE,
                "3000.00",
                "25000.00",
                "10000.00",
                15
        );

        LocalDateTime start = LocalDateTime.of(2024, 3, 15, 14, 0);
        LocalDateTime end = LocalDateTime.of(2024, 3, 15, 14, 12);

        BigDecimal total = billingService.calculateAmount(start, end, motorcycleRate);

        assertEquals(new BigDecimal("0.00"), total);
    }

    @Test
    void exactThirtyMinuteBoundaryAfterGracePeriod_doesNotRoundUpExtraBlock() {
        // Total durasi: 09:00 -> 10:15 = 75 menit. Grace 15 menit -> sisa 60 menit = tepat 2 blok 30 menit.
        RateCard carRate = buildRateCard(
                VehicleType.CAR,
                "5000.00",
                "50000.00",
                "20000.00",
                15
        );

        LocalDateTime start = LocalDateTime.of(2024, 3, 15, 9, 0);
        LocalDateTime end = LocalDateTime.of(2024, 3, 15, 10, 15);

        // 2 blok * (5000 / 2 = 2500) = 5000.00
        assertEquals(new BigDecimal("5000.00"), billingService.calculateAmount(start, end, carRate));
    }

    @Test
    void multiNightStay_twoMidnightCrossings_appliesOvernightSurchargeTwice() {
        RateCard carRate = buildRateCard(
                VehicleType.CAR,
                "10000.00",
                "500000.00",
                "20000.00",
                15
        );

        // 15 Mar 22:00 -> 17 Mar 00:15 (melewati tengah malam 16 Mar dan 17 Mar = 2 kali)
        // Total durasi = 26 jam 15 menit = 1575 menit; grace 15 menit -> 1560 menit billed
        LocalDateTime start = LocalDateTime.of(2024, 3, 15, 22, 0);
        LocalDateTime end = LocalDateTime.of(2024, 3, 17, 0, 15);

        Reservation reservation = new Reservation();
        reservation.assignGeneratedId("RES-MULTI-1");
        reservation.setLotId("LOT-JKT01");
        reservation.setSlotId("A-01");
        reservation.setVehicleType(VehicleType.CAR);
        reservation.setLicensePlate("B 7777 MLT");
        reservation.setCustomerId("CUST-077");
        reservation.setPlannedStartTime(start);
        reservation.setPlannedEndTime(LocalDateTime.of(2024, 3, 17, 1, 0));
        reservation.setActualStartTime(start);
        reservation.setActualEndTime(end);
        reservation.setStatus(ReservationStatus.COMPLETED);

        ParkingInvoice invoice = billingService.generateInvoice(reservation, carRate);

        assertNotNull(invoice.getInvoiceId());
        assertEquals(1560L, invoice.getBilledDurationMinutes());
        assertEquals(new BigDecimal("40000.00"), invoice.getOvernightSurchargeApplied());
        assertEquals(new BigDecimal("0.00"), invoice.getDiscountAmount());
        assertEquals(
                invoice.getBaseAmount().add(new BigDecimal("40000.00")),
                invoice.getTotalAmount()
        );
    }

    private RateCard buildRateCard(
            VehicleType type,
            String hourly,
            String dailyCap,
            String overnight,
            int graceMinutes
    ) {
        RateCard card = new RateCard();
        card.setVehicleType(type);
        card.setHourlyRate(new BigDecimal(hourly));
        card.setDailyCap(new BigDecimal(dailyCap));
        card.setOvernightSurcharge(new BigDecimal(overnight));
        card.setGracePeriodMinutes(graceMinutes);
        return card;
    }
}
