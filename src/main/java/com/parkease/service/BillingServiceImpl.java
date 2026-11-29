package com.parkease.service;

import com.parkease.domain.DomainGuard;
import com.parkease.domain.entity.ParkingInvoice;
import com.parkease.domain.entity.RateCard;
import com.parkease.domain.entity.Reservation;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

@Service
public class BillingServiceImpl implements BillingService{


    private static final int SCALE = 2;
    private static final RoundingMode ROUNDING = RoundingMode.HALF_UP;
    private static final long BLOCK_MINUTES = 30L;

    private final Clock clock;

    public BillingServiceImpl(Clock clock) {
        this.clock = clock;
    }
    @Override
    public BigDecimal calculateAmount(
            LocalDateTime actualStart,
            LocalDateTime actualEnd,
            RateCard rateCard
    ) {
        Objects.requireNonNull(actualStart, "actualStart must not be null");
        Objects.requireNonNull(actualEnd, "actualEnd must not be null");
        Objects.requireNonNull(rateCard, "rateCard must not be null");

        if (actualEnd.isBefore(actualStart)) {
            throw new IllegalArgumentException("actualEnd must not be before actualStart");
        }
        DomainGuard.requireNonNegative(rateCard.getHourlyRate(), "hourlyRate");
        DomainGuard.requireNonNegative(rateCard.getDailyCap(), "dailyCap");
        DomainGuard.requireNonNegative(rateCard.getOvernightSurcharge(), "overnightSurcharge");
        DomainGuard.requireNonNegative(rateCard.getGracePeriodMinutes(), "gracePeriodMinutes");

        BillingBreakdown breakdown = computeBreakdown(actualStart, actualEnd, rateCard, BigDecimal.ZERO);
        return breakdown.totalAmount();
    }

    @Override
    public ParkingInvoice generateInvoice(Reservation reservation, RateCard rateCard) {
        Objects.requireNonNull(reservation, "reservation must not be null");
        Objects.requireNonNull(rateCard, "rateCard must not be null");

        LocalDateTime start = Objects.requireNonNull(
                reservation.getActualStartTime(), "reservation actualStartTime must not be null"
        );
        LocalDateTime end = Objects.requireNonNull(
                reservation.getActualEndTime(), "reservation actualEndTime must not be null"
        );

        BillingBreakdown breakdown = computeBreakdown(start, end, rateCard, BigDecimal.ZERO);

        ParkingInvoice invoice = new ParkingInvoice();
        invoice.assignGeneratedId("INV-" + UUID.randomUUID());
        invoice.setReservationId(reservation.getReservationId());
        invoice.setCustomerId(reservation.getCustomerId());
        invoice.setBilledDurationMinutes(breakdown.billedDurationMinutes());
        invoice.setBaseAmount(breakdown.baseAmount());
        invoice.setOvernightSurchargeApplied(breakdown.overnightSurchargeApplied());
        invoice.setDiscountAmount(breakdown.discountAmount());
        invoice.setTotalAmount(breakdown.totalAmount());
        invoice.setGeneratedAt(LocalDateTime.now(clock));
        return invoice;
    }

    private BillingBreakdown computeBreakdown(
            LocalDateTime start,
            LocalDateTime end,
            RateCard rateCard,
            BigDecimal rawDiscount
    ) {
        //Deduct gracePeriodMinutes from the total duration. If remaining duration <= 0, total charge is Rp 0
        long totalMinutes = Duration.between(start, end).toMinutes();
        long graceMinutes = rateCard.getGracePeriodMinutes();
        long billedMinutes = Math.max(0L, totalMinutes - graceMinutes);

        BigDecimal zero = BigDecimal.ZERO.setScale(SCALE, ROUNDING);
        BigDecimal discount = rawDiscount == null
                ? zero
                : rawDiscount.max(BigDecimal.ZERO).setScale(SCALE, ROUNDING);

        if (billedMinutes <= 0L) {
            return new BillingBreakdown(0L, zero, zero, discount, zero);
        }

        BigDecimal hourlyRate = rateCard.getHourlyRate();
        //Apply hourlyRate per 30-minute block (i.e., half the hourly rate per block)
        BigDecimal blockRate = hourlyRate.divide(BigDecimal.valueOf(2), 4, ROUNDING);
        BigDecimal dailyCap = rateCard.getDailyCap().setScale(SCALE, ROUNDING);
        // Sum all daily charges and surcharges to get baseAmount + overnightSurchargeApplied
        BigDecimal baseAmount = calculateDailyCappedBaseAmount(
                start,
                end,
                graceMinutes,
                blockRate,
                dailyCap
        );
        //If the vehicle stays past midnight (00:00), apply overnightSurcharge once per midnight crossing:
        long midnightCrossings = Math.max(
                0L,
                ChronoUnit.DAYS.between(start.toLocalDate(), end.toLocalDate())
        );

        BigDecimal overnightApplied = rateCard.getOvernightSurcharge()
                .multiply(BigDecimal.valueOf(midnightCrossings))
                .setScale(SCALE, ROUNDING);
        // totalAmount = baseAmount + overnightSurchargeApplied - discountAmount
        BigDecimal totalAmount = baseAmount
                .add(overnightApplied)
                .subtract(discount)
                .max(BigDecimal.ZERO)
                .setScale(SCALE, ROUNDING);

        return new BillingBreakdown(
                billedMinutes,
                baseAmount,
                overnightApplied,
                discount,
                totalAmount
        );
    }

    /**
     * Memecah rentang waktu [start, end] per hari kalender.
     * Grace period dipotong dari awal durasi aktif secara berurutan per hari.
     */
    private BigDecimal calculateDailyCappedBaseAmount(
            LocalDateTime start,
            LocalDateTime end,
            long graceMinutes,
            BigDecimal blockRate,
            BigDecimal dailyCap
    ) {
        long remainingGrace = graceMinutes;
        BigDecimal totalBase = BigDecimal.ZERO.setScale(SCALE, ROUNDING);

        LocalDate currentDate = start.toLocalDate();
        LocalDate endDate = end.toLocalDate();

        while (!currentDate.isAfter(endDate)) {
            LocalDateTime dayStart = currentDate.equals(start.toLocalDate())
                    ? start
                    : currentDate.atStartOfDay();

            LocalDateTime dayEnd = currentDate.equals(end.toLocalDate())
                    ? end
                    : currentDate.atTime(23, 59);

            long dayMinutes = Math.max(0L, Duration.between(dayStart, dayEnd).toMinutes());

            long deductedGrace = Math.min(remainingGrace, dayMinutes);
            remainingGrace -= deductedGrace;

            long billableDayMinutes = dayMinutes - deductedGrace;
            if (billableDayMinutes > 0L) {

                //Bill in full 30-minute increments after the grace period. Round up any partial 30-minute block
                long blocks = (billableDayMinutes + BLOCK_MINUTES - 1L) / BLOCK_MINUTES;
                //Apply dailyCap per calendar day: if charges for a single calendar day exceed dailyCap, cap that day's charge:
                BigDecimal rawDayCharge = blockRate
                        .multiply(BigDecimal.valueOf(blocks))
                        .setScale(SCALE, ROUNDING);

                BigDecimal cappedDayCharge = rawDayCharge.min(dailyCap);
                totalBase = totalBase.add(cappedDayCharge);
            }

            currentDate = currentDate.plusDays(1);
        }

        return totalBase.setScale(SCALE, ROUNDING);
    }

    private record BillingBreakdown(
            long billedDurationMinutes,
            BigDecimal baseAmount,
            BigDecimal overnightSurchargeApplied,
            BigDecimal discountAmount,
            BigDecimal totalAmount
    ) {
    }
}
