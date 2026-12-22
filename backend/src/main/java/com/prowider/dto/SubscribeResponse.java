package com.prowider.dto;

import com.prowider.entity.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record SubscribeResponse(
        Long paymentId,
        String externalOrderId,
        Long providerId,
        String providerName,
        BigDecimal amount,
        PaymentStatus status,
        Instant createdAt
) {}
