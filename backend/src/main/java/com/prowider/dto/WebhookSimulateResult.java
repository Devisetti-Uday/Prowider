package com.prowider.dto;

import java.util.Map;

public record WebhookSimulateResult(
        String scenario,
        int httpStatus,
        String eventId,
        String externalOrderId,
        String signatureUsed,
        boolean signatureValid,
        Map<String, Object> webhookResponse,
        Map<String, Object> firstAttemptResponse,
        String message
) {}
