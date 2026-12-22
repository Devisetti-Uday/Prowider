package com.prowider.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record SubscribeRequest(
        @NotNull(message = "providerId is required")
        Long providerId,
        @DecimalMin(value = "1.00", message = "amount must be positive")
        BigDecimal amount
) {}
