package com.prowider.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record WebhookSimulateRequest(
        @NotNull(message = "providerId is required")
        Long providerId,

        @NotBlank(message = "scenario is required")
        String scenario, // payment-success | payment-failed | duplicate-webhook | invalid-signature

        BigDecimal amount,
        String externalOrderId,
        String eventId
) {}
