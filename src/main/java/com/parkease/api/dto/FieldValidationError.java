package com.parkease.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;
import java.util.List;

public record FieldValidationError(
        String field,
        String reason
) {
}

