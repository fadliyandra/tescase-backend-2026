package com.parkease.service;

import com.parkease.api.dto.request.ReservationRequest;
import com.parkease.domain.ReservationStatus;
import com.parkease.domain.SlotStatus;
import com.parkease.domain.VehicleType;
import com.parkease.domain.entity.OperatingHours;
import com.parkease.domain.entity.ParkingInvoice;
import com.parkease.domain.entity.ParkingLot;
import com.parkease.domain.entity.ParkingSlot;
import com.parkease.domain.entity.RateCard;
import com.parkease.domain.entity.Reservation;
import com.parkease.exception.SlotUnavailableException;
import com.parkease.repository.LotLockManager;
import com.parkease.repository.ParkingInvoiceRepository;
import com.parkease.repository.ParkingLotRepository;
import com.parkease.repository.ParkingSlotRepository;
import com.parkease.repository.RateCardRepository;
import com.parkease.repository.ReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DataJpaTest
public class ReservationServiceTest {
    @Autowired
    private ParkingLotRepository lotRepository;

    @Autowired
    private ParkingSlotRepository slotRepository;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private RateCardRepository rateCardRepository;

    @Autowired
    private ParkingInvoiceRepository invoiceRepository;

    private LotLockManager lockManager;
    private BillingService billingService;
    private ReservationService reservationService;

    private ParkingLot lot;

    @BeforeEach
    void setUp() {
        lockManager = new LotLockManager();
        billingService = mock(BillingService.class);
        Clock fixedClock = Clock.fixed(Instant.parse("2024-03-15T08:00:00Z"), ZoneOffset.UTC);

        reservationService = new ReservationServiceImpl(
                lotRepository,
                slotRepository,
                reservationRepository,
                rateCardRepository,
                invoiceRepository,
                lockManager,
                billingService,
                fixedClock
        );

        lot = new ParkingLot();
        lot.setLotId("LOT-JKT01");
        lot.setName("Jakarta Central");
        lot.setLocation("Sudirman");

        List<OperatingHours> hours = new ArrayList<>();
        for (DayOfWeek day : DayOfWeek.values()) {
            OperatingHours oh = new OperatingHours();
            oh.setLot(lot);
            oh.setDayOfWeek(day);
            oh.setTwentyFourHours(true);
            oh.setOpenTime(LocalTime.MIDNIGHT);
            oh.setCloseTime(LocalTime.of(23, 59));
            hours.add(oh);
        }
        lot.setOperatingHours(hours);

        List<ParkingSlot> slots = new ArrayList<>();
        slots.add(buildSlot(lot, "B-01", VehicleType.CAR, SlotStatus.AVAILABLE, 1));
        slots.add(buildSlot(lot, "A-02", VehicleType.CAR, SlotStatus.AVAILABLE, 0));
        slots.add(buildSlot(lot, "A-01", VehicleType.CAR, SlotStatus.AVAILABLE, 0));
        lot.setSlots(slots);

        lotRepository.saveAndFlush(lot);

        RateCard carRate = new RateCard();
        carRate.setVehicleType(VehicleType.CAR);
        carRate.setHourlyRate(new BigDecimal("5000.00"));
        carRate.setDailyCap(new BigDecimal("50000.00"));
        carRate.setOvernightSurcharge(new BigDecimal("20000.00"));
        carRate.setGracePeriodMinutes(15);
        rateCardRepository.saveAndFlush(carRate);

        when(billingService.generateInvoice(any(), any())).thenAnswer(invocation -> {
            Reservation res = invocation.getArgument(0);
            ParkingInvoice invoice = new ParkingInvoice();
            invoice.assignGeneratedId("INV-TEST-1");
            invoice.setReservationId(res.getReservationId());
            invoice.setCustomerId(res.getCustomerId());
            invoice.setBilledDurationMinutes(60L);
            invoice.setBaseAmount(new BigDecimal("5000.00"));
            invoice.setOvernightSurchargeApplied(new BigDecimal("0.00"));
            invoice.setDiscountAmount(new BigDecimal("0.00"));
            invoice.setTotalAmount(new BigDecimal("5000.00"));
            invoice.setGeneratedAt(LocalDateTime.of(2024, 3, 15, 10, 0));
            return invoice;
        });
    }

    //Successfully create a reservation and verify slot status changes to RESERVED:
    @Test
    void createReservation_shouldPickLowestFloorThenSlotIdAndMarkReserved() {
        ReservationRequest request = new ReservationRequest(
                "LOT-JKT01",
                VehicleType.CAR,
                "B 1234 XYZ",
                "CUST-001",
                LocalDateTime.of(2024, 3, 15, 9, 0),
                LocalDateTime.of(2024, 3, 15, 11, 0)
        );

        Reservation reservation = reservationService.createReservation(request);

        assertNotNull(reservation.getReservationId());
        assertEquals("A-01", reservation.getSlotId());
        assertEquals(ReservationStatus.PENDING, reservation.getStatus());

        ParkingSlot slotA01 = slotRepository.findByLot_LotIdAndSlotId("LOT-JKT01", "A-01").orElseThrow();
        assertEquals(SlotStatus.RESERVED, slotA01.getStatus());
    }
    //Attempt to double-book the same slot for an overlapping window — expect an exception:
    @Test
    void createReservation_overlappingWindowWhenSlotsFull_shouldThrowConflictException() {
        LocalDateTime start = LocalDateTime.of(2024, 3, 15, 9, 0);
        LocalDateTime end = LocalDateTime.of(2024, 3, 15, 11, 0);

        for (int i = 1; i <= 3; i++) {
            reservationService.createReservation(new ReservationRequest(
                    "LOT-JKT01",
                    VehicleType.CAR,
                    "B " + i + "000 ABC",
                    "CUST-00" + i,
                    start,
                    end
            ));
        }

        assertThrows(SlotUnavailableException.class, () -> reservationService.createReservation(
                new ReservationRequest(
                        "LOT-JKT01",
                        VehicleType.CAR,
                        "B 9999 ZZZ",
                        "CUST-004",
                        LocalDateTime.of(2024, 3, 15, 10, 0),
                        LocalDateTime.of(2024, 3, 15, 12, 0)
                )
        ));
    }

    @Test
    void lotLockManager_concurrentSameLot_serializesAccess() throws Exception {
        LotLockManager manager = new LotLockManager();
        int threads = 6;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger activeInsideLock = new AtomicInteger(0);
        AtomicInteger maxConcurrent = new AtomicInteger(0);
        AtomicInteger completed = new AtomicInteger(0);

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(executor.submit(() -> {
                ready.countDown();
                start.await();
                return manager.withLotLock("LOT-JKT01", () -> {
                    int current = activeInsideLock.incrementAndGet();
                    maxConcurrent.accumulateAndGet(current, Math::max);
                    try {
                        Thread.sleep(20);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        activeInsideLock.decrementAndGet();
                    }
                    completed.incrementAndGet();
                    return null;
                });
            }));
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        for (Future<?> f : futures) {
            f.get(5, TimeUnit.SECONDS);
        }
        executor.shutdown();

        assertEquals(threads, completed.get());
        assertEquals(1, maxConcurrent.get());
    }
    //Check-in more than 30 minutes late — expect status to become NO_SHOW
    @Test
    void checkIn_moreThan30MinutesLate_shouldMarkNoShowAndReleaseSlot() {
        Reservation created = reservationService.createReservation(new ReservationRequest(
                "LOT-JKT01",
                VehicleType.CAR,
                "B 1234 XYZ",
                "CUST-001",
                LocalDateTime.of(2024, 3, 15, 9, 0),
                LocalDateTime.of(2024, 3, 15, 11, 0)
        ));

        Reservation result = reservationService.checkIn(
                created.getReservationId(),
                LocalDateTime.of(2024, 3, 15, 9, 31)
        );

        assertEquals(ReservationStatus.NO_SHOW, result.getStatus());
        ParkingSlot slot = slotRepository.findByLot_LotIdAndSlotId("LOT-JKT01", created.getSlotId()).orElseThrow();
        assertEquals(SlotStatus.AVAILABLE, slot.getStatus());
    }
    //Cancel a PENDING reservation — verify slot returns to AVAILABLE
    @Test
    void cancelReservation_pending_shouldReleaseSlotAndSetLateCancellationFlag() {
        Clock lateCancelClock = Clock.fixed(Instant.parse("2024-03-15T08:40:00Z"), ZoneOffset.UTC);
        ReservationService lateService = new ReservationServiceImpl(
                lotRepository,
                slotRepository,
                reservationRepository,
                rateCardRepository,
                invoiceRepository,
                lockManager,
                billingService,
                lateCancelClock
        );

        Reservation created = lateService.createReservation(new ReservationRequest(
                "LOT-JKT01",
                VehicleType.CAR,
                "B 1234 XYZ",
                "CUST-001",
                LocalDateTime.of(2024, 3, 15, 9, 0),
                LocalDateTime.of(2024, 3, 15, 11, 0)
        ));

        Reservation cancelled = lateService.cancelReservation(created.getReservationId(), "change of plans");

        assertEquals(ReservationStatus.CANCELLED, cancelled.getStatus());
        assertTrue(cancelled.isLateCancellation());

        ParkingSlot slot = slotRepository.findByLot_LotIdAndSlotId("LOT-JKT01", created.getSlotId()).orElseThrow();
        assertEquals(SlotStatus.AVAILABLE, slot.getStatus());
    }
    //Cancel a PENDING reservation — verify slot returns to AVAILABLE
    @Test
    void cancelReservation_moreThan30MinutesBeforeStart_shouldNotBeLateCancellation() {
        Reservation created = reservationService.createReservation(new ReservationRequest(
                "LOT-JKT01",
                VehicleType.CAR,
                "B 1234 XYZ",
                "CUST-001",
                LocalDateTime.of(2024, 3, 15, 9, 0),
                LocalDateTime.of(2024, 3, 15, 11, 0)
        ));

        Reservation cancelled = reservationService.cancelReservation(created.getReservationId(), "early cancel");

        assertEquals(ReservationStatus.CANCELLED, cancelled.getStatus());
        assertFalse(cancelled.isLateCancellation());
    }
    //Extend an active reservation into a window that is already booked by another customer — expect an exception
    @Test
    void extendReservation_intoWindowBookedByAnotherCustomer_shouldThrowException() {
        slotRepository.findByLot_LotIdAndSlotId("LOT-JKT01", "A-02").ifPresent(s -> {
            s.setStatus(SlotStatus.MAINTENANCE);
            slotRepository.save(s);
        });
        slotRepository.findByLot_LotIdAndSlotId("LOT-JKT01", "B-01").ifPresent(s -> {
            s.setStatus(SlotStatus.MAINTENANCE);
            slotRepository.saveAndFlush(s);
        });

        Reservation first = reservationService.createReservation(new ReservationRequest(
                "LOT-JKT01",
                VehicleType.CAR,
                "B 1111 AAA",
                "CUST-001",
                LocalDateTime.of(2024, 3, 15, 9, 0),
                LocalDateTime.of(2024, 3, 15, 11, 0)
        ));

        reservationService.createReservation(new ReservationRequest(
                "LOT-JKT01",
                VehicleType.CAR,
                "B 2222 BBB",
                "CUST-002",
                LocalDateTime.of(2024, 3, 15, 11, 0),
                LocalDateTime.of(2024, 3, 15, 13, 0)
        ));

        reservationService.checkIn(first.getReservationId(), LocalDateTime.of(2024, 3, 15, 9, 0));

        assertThrows(SlotUnavailableException.class, () -> reservationService.extendReservation(
                first.getReservationId(),
                LocalDateTime.of(2024, 3, 15, 12, 0)
        ));
    }

    private ParkingSlot buildSlot(
            ParkingLot parkingLot,
            String slotId,
            VehicleType vehicleType,
            SlotStatus status,
            int floorLevel
    ) {
        ParkingSlot slot = new ParkingSlot();
        slot.setLot(parkingLot);
        slot.setSlotId(slotId);
        slot.setVehicleType(vehicleType);
        slot.setStatus(status);
        slot.setFloorLevel(floorLevel);
        return slot;
    }
}
