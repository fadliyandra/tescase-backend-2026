package com.parkease.config;

import com.parkease.domain.SlotStatus;
import com.parkease.domain.VehicleType;
import com.parkease.domain.entity.OperatingHours;
import com.parkease.domain.entity.ParkingLot;
import com.parkease.domain.entity.ParkingSlot;
import com.parkease.domain.entity.RateCard;
import com.parkease.repository.ParkingLotRepository;
import com.parkease.repository.RateCardRepository;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Configuration
public class DataSeeder {

    private static final String DEFAULT_LOT_ID = "LOT-JKT01";

    @Bean
    @Transactional
    public ApplicationRunner seedInitialData(
            ParkingLotRepository lotRepository,
            RateCardRepository rateCardRepository
    ) {
        return args -> {
            seedRateCards(rateCardRepository);
            seedDefaultLot(lotRepository);
        };
    }

    private void seedRateCards(RateCardRepository rateCardRepository) {
        saveRateCardIfMissing(
                rateCardRepository,
                VehicleType.CAR,
                new BigDecimal("5000.00"),
                new BigDecimal("50000.00"),
                new BigDecimal("20000.00"),
                15
        );
        saveRateCardIfMissing(
                rateCardRepository,
                VehicleType.MOTORCYCLE,
                new BigDecimal("3000.00"),
                new BigDecimal("25000.00"),
                new BigDecimal("10000.00"),
                15
        );
        saveRateCardIfMissing(
                rateCardRepository,
                VehicleType.TRUCK,
                new BigDecimal("15000.00"),
                new BigDecimal("120000.00"),
                new BigDecimal("30000.00"),
                15
        );
    }

    private void saveRateCardIfMissing(
            RateCardRepository rateCardRepository,
            VehicleType type,
            BigDecimal hourlyRate,
            BigDecimal dailyCap,
            BigDecimal overnightSurcharge,
            int gracePeriodMinutes
    ) {
        if (rateCardRepository.existsById(type)) {
            return;
        }
        RateCard card = new RateCard();
        card.setVehicleType(type);
        card.setHourlyRate(hourlyRate);
        card.setDailyCap(dailyCap);
        card.setOvernightSurcharge(overnightSurcharge);
        card.setGracePeriodMinutes(gracePeriodMinutes);
        rateCardRepository.save(card);
    }

    private void seedDefaultLot(ParkingLotRepository lotRepository) {
        if (lotRepository.existsById(DEFAULT_LOT_ID)) {
            return;
        }

        ParkingLot lot = new ParkingLot();
        lot.setLotId(DEFAULT_LOT_ID);
        lot.setName("ParkEase Jakarta Central");
        lot.setLocation("Jl. Jend. Sudirman Kav. 52, Jakarta");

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
        slots.add(buildSlot(lot, "M-01", VehicleType.MOTORCYCLE, SlotStatus.AVAILABLE, 0));
        slots.add(buildSlot(lot, "M-02", VehicleType.MOTORCYCLE, SlotStatus.AVAILABLE, 0));
        slots.add(buildSlot(lot, "A-01", VehicleType.CAR, SlotStatus.AVAILABLE, 0));
        slots.add(buildSlot(lot, "A-02", VehicleType.CAR, SlotStatus.AVAILABLE, 0));
        slots.add(buildSlot(lot, "B-01", VehicleType.CAR, SlotStatus.AVAILABLE, 1));
        slots.add(buildSlot(lot, "T-01", VehicleType.TRUCK, SlotStatus.AVAILABLE, 1));
        lot.setSlots(slots);

        lotRepository.save(lot);
    }

    private ParkingSlot buildSlot(
            ParkingLot lot,
            String slotId,
            VehicleType vehicleType,
            SlotStatus status,
            int floorLevel
    ) {
        ParkingSlot slot = new ParkingSlot();
        slot.setLot(lot);
        slot.setSlotId(slotId);
        slot.setVehicleType(vehicleType);
        slot.setStatus(status);
        slot.setFloorLevel(floorLevel);
        return slot;
    }
}
