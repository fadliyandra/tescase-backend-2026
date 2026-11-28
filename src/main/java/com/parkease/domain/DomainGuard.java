package com.parkease.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.regex.Pattern;
public final class DomainGuard {
    public static final Pattern LOT_ID_PATTERN = Pattern.compile("^LOT-[A-Z0-9]{3,8}$");

    private DomainGuard() {
    }

    public static void requireValidLotId(String lotId) {
        if (lotId == null || !LOT_ID_PATTERN.matcher(lotId).matches()) {
            throw new IllegalArgumentException("lotId must match pattern LOT-[A-Z0-9]{3,8}");
        }
    }

    public static void requireNonBlank(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
    }

    public static void requireValidTimeWindow(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null) {
            throw new IllegalArgumentException("start and end time must not be null");
        }
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("end time must be after start time");
        }
    }

    public static void requireNonNegative(BigDecimal value, String fieldName) {
        if (value == null || value.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException(fieldName + " must not be null or negative");
        }
    }

    public static void requireNonNegative(int value, String fieldName) {
        if (value < 0) {
            throw new IllegalArgumentException(fieldName + " must not be negative");
        }
    }
}
