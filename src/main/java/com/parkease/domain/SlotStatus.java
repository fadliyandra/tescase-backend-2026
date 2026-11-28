package com.parkease.domain;

public enum SlotStatus {

    AVAILABLE,
    OCCUPIED,
    RESERVED,
    MAINTENANCE;

    public boolean isAvailableForBooking() {
        return this == AVAILABLE;
    }

    public boolean isOccupiedOrReserved() {
        return this == OCCUPIED || this == RESERVED;
    }
}
