package com.parkease.api.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.parkease.domain.SlotStatus;
import com.parkease.domain.VehicleType;

public record AvailableSlotResponse(
        String lotId,
        String slotId,
        int floorLevel,
        VehicleType vehicleType,
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        SlotStatus status
) {
}
