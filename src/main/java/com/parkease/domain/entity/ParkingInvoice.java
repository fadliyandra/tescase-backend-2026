package com.parkease.domain.entity;


import com.parkease.domain.DomainGuard;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "parking_invoices")
@Getter
@Setter
@NoArgsConstructor
public class ParkingInvoice {

    @Id
    @NotBlank
    @Setter(AccessLevel.PROTECTED)
    @Column(name = "invoice_id", length = 50, nullable = false)
    private String invoiceId;

    @NotBlank
    @Column(name = "reservation_id", length = 50, nullable = false, unique = true)
    private String reservationId;

    @NotBlank
    @Column(name = "customer_id", length = 64, nullable = false)
    private String customerId;

    @PositiveOrZero
    @Column(name = "billed_duration_minutes", nullable = false)
    private long billedDurationMinutes;

    @NotNull
    @PositiveOrZero
    @Column(name = "base_amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal baseAmount;

    @NotNull
    @PositiveOrZero
    @Column(name = "overnight_surcharge_applied", precision = 12, scale = 2, nullable = false)
    private BigDecimal overnightSurchargeApplied;

    @NotNull
    @PositiveOrZero
    @Column(name = "discount_amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal discountAmount;

    @NotNull
    @PositiveOrZero
    @Column(name = "total_amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal totalAmount;

    @NotNull
    @Column(name = "generated_at", nullable = false)
    private LocalDateTime generatedAt;

    public void assignGeneratedId(String invoiceId) {
        DomainGuard.requireNonBlank(invoiceId, "invoiceId");
        this.invoiceId = invoiceId;
    }
}
