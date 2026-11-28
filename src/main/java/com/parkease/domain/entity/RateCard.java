package com.parkease.domain.entity;

import com.parkease.domain.VehicleType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "rate_cards")
@Getter
@Setter
@NoArgsConstructor
public class RateCard {
    @Id
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_type", length = 20, nullable = false)
    private VehicleType vehicleType;

    @NotNull
    @PositiveOrZero
    @Column(name = "hourly_rate", precision = 12, scale = 2, nullable = false)
    private BigDecimal hourlyRate;

    @NotNull
    @PositiveOrZero
    @Column(name = "daily_cap", precision = 12, scale = 2, nullable = false)
    private BigDecimal dailyCap;

    @NotNull
    @PositiveOrZero
    @Column(name = "overnight_surcharge", precision = 12, scale = 2, nullable = false)
    private BigDecimal overnightSurcharge;

    @PositiveOrZero
    @Column(name = "grace_period_minutes", nullable = false)
    private int gracePeriodMinutes = 15;
}
