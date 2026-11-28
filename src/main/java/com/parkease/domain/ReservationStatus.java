package com.parkease.domain;

import java.util.Set;

public enum ReservationStatus {

    PENDING,
    ACTIVE,
    COMPLETED,
    CANCELLED,
    NO_SHOW;

    public boolean isActiveOrPending() {
        return this == PENDING || this == ACTIVE;
    }

    public boolean canBeCancelled() {
        return this == PENDING || this == ACTIVE;
    }

    public boolean canCheckIn() {
        return this == PENDING;
    }

    public boolean canCheckOut() {
        return this == ACTIVE;
    }

    public boolean canExtend() {
        return this == PENDING || this == ACTIVE;
    }

    public boolean isTerminal() {
        return Set.of(COMPLETED, CANCELLED, NO_SHOW).contains(this);
    }
}
