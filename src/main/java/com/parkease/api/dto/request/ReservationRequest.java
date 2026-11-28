package com.parkease.api.dto.request;

import com.parkease.domain.VehicleType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
public record ReservationRequest (
        @NotBlank
        @Pattern(regexp = "^LOT-[A-Z0-9]{3,8}$", message = "lotId must match pattern LOT-[A-Z0-9]{3,8}")
        String lotId,

        @NotNull
        VehicleType vehicleType,

        @NotBlank
        @Size(max = 20)
        String licensePlate,

        @NotBlank
        @Size(max = 64)
        String customerId,

        @NotNull
        LocalDateTime plannedStartTime,

        @NotNull
        LocalDateTime plannedEndTime
) {
}
