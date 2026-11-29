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
    //Standard billing with no cap, no overnight (Case A above)
    @Test
    void caseA_standardHourlyBillingCar_noCapNoOvernight() {
        RateCard carRate = buildRateCard(
                VehicleType.CAR,
                "5000.00",
                "50000.00",
                "20000.00",
                15
        );
        //Case A — Standard hourly billing (CAR)
        LocalDateTime start = LocalDateTime.of(2024, 3, 15, 9, 0);
        LocalDateTime end = LocalDateTime.of(2024, 3, 15, 12, 45);

        BigDecimal total = billingService.calculateAmount(start, end, carRate);

        assertEquals(new BigDecimal("17500.00"), total);
    }
    //Multi-day stay with daily cap and overnight surcharge (Case B above)
    @Test
    void caseB_dailyCapAppliedTruck_singleMidnightCrossing() {
        RateCard truckRate = buildRateCard(
                VehicleType.TRUCK,
                "15000.00",
                "120000.00",
                "30000.00",
                15
        );
        //Case B — Daily cap applied (TRUCK)
        LocalDateTime start = LocalDateTime.of(2024, 3, 15, 7, 0);
        LocalDateTime end = LocalDateTime.of(2024, 3, 16, 9, 0);

        BigDecimal total = billingService.calculateAmount(start, end, truckRate);

        assertEquals(new BigDecimal("270000.00"), total);
    }

    //Stay fully within grace period results in Rp 0.00 charge (Case C above)
    @Test
    void caseC_gracePeriodCoversEntireStayMotorcycle_returnsZero() {
        RateCard motorcycleRate = buildRateCard(
                VehicleType.MOTORCYCLE,
                "3000.00",
                "25000.00",
                "10000.00",
                15
        );
        //Case C — Grace period covers entire stay (MOTORCYCLE)
        LocalDateTime start = LocalDateTime.of(2024, 3, 15, 14, 0);
        LocalDateTime end = LocalDateTime.of(2024, 3, 15, 14, 12);

        BigDecimal total = billingService.calculateAmount(start, end, motorcycleRate);

        assertEquals(new BigDecimal("0.00"), total);
    }
    //Exactly on a 30-minute boundary — no rounding up should occur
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
    //Two midnight crossings (3-day stay) — surcharge applied twice
    @Test
    void multiNightStay_twoMidnightCrossings_appliesOvernightSurchargeTwice() {
        RateCard carRate = buildRateCard(
                VehicleType.CAR,
                "10000.00",
                "500000.00",
                "20000.00",
                15
        );

        // 2024-03-15 09:00 -> 2024-03-17 11:00:
        // Total durasi = 50 jam = 3000 menit; grace 15 menit -> 2985 menit billed
        // Melewati 2 tengah malam (pergantian ke 16 Mar dan 17 Mar) -> surcharge 2 x 20000.00 = 40000.00
        LocalDateTime start = LocalDateTime.of(2024, 3, 15, 9, 0);
        LocalDateTime end = LocalDateTime.of(2024, 3, 17, 11, 0);

        Reservation reservation = new Reservation();
        reservation.assignGeneratedId("RES-MULTI-1");
        reservation.setLotId("LOT-JKT01");
        reservation.setSlotId("A-01");
        reservation.setVehicleType(VehicleType.CAR);
        reservation.setLicensePlate("B 7777 MLT");
        reservation.setCustomerId("CUST-077");
        reservation.setPlannedStartTime(start);
        reservation.setPlannedEndTime(LocalDateTime.of(2024, 3, 17, 12, 0));
        reservation.setActualStartTime(start);
        reservation.setActualEndTime(end);
        reservation.setStatus(ReservationStatus.COMPLETED);

        ParkingInvoice invoice = billingService.generateInvoice(reservation, carRate);

        assertNotNull(invoice.getInvoiceId());
        assertEquals("RES-MULTI-1", invoice.getReservationId());
        assertEquals("CUST-077", invoice.getCustomerId());
        assertEquals(2985L, invoice.getBilledDurationMinutes());
        assertEquals(new BigDecimal("40000.00"), invoice.getOvernightSurchargeApplied());
        assertEquals(new BigDecimal("0.00"), invoice.getDiscountAmount());
        assertNotNull(invoice.getGeneratedAt());

        // 2985 menit -> ceil(2985 / 30) = 100 blok * (10000 / 2 = 5000.00) = 500000.00 (jika dihitung total durasi)
        BigDecimal expectedBase = new BigDecimal("500000.00");
        BigDecimal expectedOvernight = new BigDecimal("40000.00");
        assertEquals(0, expectedBase.compareTo(invoice.getBaseAmount()));
        assertEquals(0, expectedOvernight.compareTo(invoice.getOvernightSurchargeApplied()));
        assertEquals(0, expectedBase.add(expectedOvernight).compareTo(invoice.getTotalAmount()));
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
