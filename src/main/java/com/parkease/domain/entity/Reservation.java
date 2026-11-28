package com.parkease.domain.entity;

import com.parkease.domain.DomainGuard;
import com.parkease.domain.ReservationStatus;
import com.parkease.domain.VehicleType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "reservations",
        indexes = {
                @Index(name = "idx_reservation_lot_slot_window", columnList = "lot_id, slot_id, planned_start_time, planned_end_time"),
                @Index(name = "idx_reservation_customer", columnList = "customer_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
public class Reservation {
    @Id
    @NotBlank
    @Setter(AccessLevel.PROTECTED)
    @Column(name = "reservation_id", length = 50, nullable = false)
    private String reservationId;

    @NotBlank
    @Pattern(regexp = "^LOT-[A-Z0-9]{3,8}$", message = "lotId must match pattern LOT-[A-Z0-9]{3,8}")
    @Column(name = "lot_id", length = 12, nullable = false)
    private String lotId;

    @NotBlank
    @Size(max = 20)
    @Column(name = "slot_id", nullable = false, length = 20)
    private String slotId;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_type", nullable = false, length = 20)
    private VehicleType vehicleType;

    @NotBlank
    @Size(max = 20)
    @Column(name = "license_plate", nullable = false, length = 20)
    private String licensePlate;

    @NotBlank
    @Size(max = 64)
    @Column(name = "customer_id", nullable = false, length = 64)
    private String customerId;

    @NotNull
    @Column(name = "planned_start_time", nullable = false)
    private LocalDateTime plannedStartTime;

    @NotNull
    @Column(name = "planned_end_time", nullable = false)
    private LocalDateTime plannedEndTime;

    @Column(name = "actual_start_time")
    private LocalDateTime actualStartTime;

    @Column(name = "actual_end_time")
    private LocalDateTime actualEndTime;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ReservationStatus status;

    @Column(name = "late_cancellation", nullable = false)
    private boolean lateCancellation;

    @Version
    @Setter(AccessLevel.NONE)
    @Column(name = "version", nullable = false)
    private Long version;

    public void assignGeneratedId(String reservationId) {
        DomainGuard.requireNonBlank(reservationId, "reservationId");
        this.reservationId = reservationId;
    }
}
