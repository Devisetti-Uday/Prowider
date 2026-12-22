package com.prowider.dto;

import com.prowider.entity.PaymentStatus;
import com.prowider.entity.WebhookEventStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record PaymentEventsResponse(
        List<PaymentDto> payments,
        List<WebhookEventDto> webhookEvents
) {
    public record PaymentDto(
            Long id,
            Long providerId,
            String providerName,
            BigDecimal amount,
            PaymentStatus status,
            String externalOrderId,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record WebhookEventDto(
            Long id,
            String eventId,
            Long paymentId,
            String externalOrderId,
            String providerName,
            String eventType,
            boolean signatureValid,
            WebhookEventStatus status,
            String payload,
            Instant processedAt
    ) {}
}
