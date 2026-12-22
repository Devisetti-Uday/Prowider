package com.prowider.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.prowider.config.AppProperties;
import com.prowider.dto.PaymentEventsResponse;
import com.prowider.dto.SubscribeRequest;
import com.prowider.dto.SubscribeResponse;
import com.prowider.entity.*;
import com.prowider.exception.ResourceNotFoundException;
import com.prowider.repository.PaymentRepository;
import com.prowider.repository.PaymentWebhookEventRepository;
import com.prowider.repository.ProviderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class SubscriptionWebhookService {

    private final ProviderRepository providerRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentWebhookEventRepository webhookEventRepository;
    private final HmacSignatureService signatureService;
    private final SseBroadcastService sseBroadcastService;
    private final AppProperties properties;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    public record WebhookProcessResult(int httpStatus, Map<String, Object> body) {}

    /**
     * Initiates a provider subscription by creating a PENDING payment record.
     * Does NOT activate the subscription or reset the provider quota.
     */
    @Transactional
    public SubscribeResponse subscribe(SubscribeRequest request) {
        ProviderEntity provider = providerRepository.findById(request.providerId())
                .orElseThrow(() -> new ResourceNotFoundException("Provider not found: " + request.providerId()));

        BigDecimal amount = request.amount() != null
                ? request.amount()
                : properties.getDefaultSubscriptionAmount();
        String externalOrderId = "ORD-" + provider.getId() + "-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase(Locale.ROOT);

        PaymentEntity payment = paymentRepository.save(PaymentEntity.builder()
                .provider(provider)
                .amount(amount)
                .status(PaymentStatus.PENDING)
                .externalOrderId(externalOrderId)
                .build());

        log.info("Created PENDING subscription payment {} (order={}) for {}",
                payment.getId(), externalOrderId, provider.getName());

        return new SubscribeResponse(
                payment.getId(),
                payment.getExternalOrderId(),
                provider.getId(),
                provider.getName(),
                payment.getAmount(),
                payment.getStatus(),
                payment.getCreatedAt()
        );
    }

    /**
     * Processes payment gateway webhook callbacks with:
     *   1. Constant-time HMAC-SHA256 signature verification
     *   2. Audit logging of every attempt (including invalid signatures)
     *   3. Strict idempotency via UNIQUE(event_id)
     *   4. Atomic quota reset on valid, non-duplicate SUCCESS payments
     */
    public WebhookProcessResult processWebhook(String rawPayload, String providedSignature) {
        JsonNode root;
        try {
            root = objectMapper.readTree(rawPayload);
        } catch (Exception ex) {
            return new WebhookProcessResult(400, Map.of(
                    "status", "BAD_REQUEST",
                    "message", "Invalid JSON payload"
            ));
        }

        String eventId = textOrDefault(root, "eventId", "evt_unknown_" + UUID.randomUUID());
        String eventType = textOrDefault(root, "eventType", "PAYMENT_EVENT");
        String externalOrderId = textOrDefault(root, "externalOrderId", null);
        String paymentStatusText = textOrDefault(root, "status", "SUCCESS").toUpperCase(Locale.ROOT);

        boolean signatureValid = signatureService.verifySignature(rawPayload, providedSignature);

        if (!signatureValid) {
            String auditEventId = ensureUniqueRejectedEventId(eventId);
            saveAuditEventSafe(auditEventId, null, eventType, false, WebhookEventStatus.REJECTED_SIGNATURE, rawPayload);
            log.warn("Rejected webhook eventId={} due to invalid HMAC signature", eventId);

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("status", "REJECTED_SIGNATURE");
            body.put("eventId", eventId);
            body.put("auditEventId", auditEventId);
            body.put("message", "Invalid X-Webhook-Signature header");
            return new WebhookProcessResult(401, body);
        }

        // Fast idempotency check
        if (webhookEventRepository.existsByEventId(eventId)) {
            log.info("Duplicate webhook received and safely ignored: eventId={}", eventId);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("status", "DUPLICATE");
            body.put("eventId", eventId);
            body.put("externalOrderId", externalOrderId);
            body.put("message", "Event already processed; quota was NOT reset a second time");
            return new WebhookProcessResult(200, body);
        }

        try {
            return transactionTemplate.execute(status -> handleValidUniqueWebhook(
                    eventId, eventType, externalOrderId, paymentStatusText, rawPayload
            ));
        } catch (DataIntegrityViolationException dupEx) {
            // Concurrent duplicate webhook lost the race on UNIQUE(event_id)
            log.info("Concurrent duplicate webhook blocked by DB UNIQUE(event_id): {}", eventId);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("status", "DUPLICATE");
            body.put("eventId", eventId);
            body.put("externalOrderId", externalOrderId);
            body.put("message", "Duplicate event blocked by database constraint; quota unchanged");
            return new WebhookProcessResult(200, body);
        }
    }

    private WebhookProcessResult handleValidUniqueWebhook(
            String eventId,
            String eventType,
            String externalOrderId,
            String paymentStatusText,
            String rawPayload
    ) {
        if (externalOrderId == null || externalOrderId.isBlank()) {
            return new WebhookProcessResult(400, Map.of(
                    "status", "BAD_REQUEST",
                    "message", "externalOrderId is required"
            ));
        }

        PaymentEntity payment = paymentRepository.findByExternalOrderIdWithProviderForUpdate(externalOrderId)
                .orElse(null);
        if (payment == null) {
            saveAuditEvent(eventId, null, eventType, true, WebhookEventStatus.FAILED, rawPayload);
            return new WebhookProcessResult(404, Map.of(
                    "status", "FAILED",
                    "eventId", eventId,
                    "message", "Payment order not found: " + externalOrderId
            ));
        }

        if ("FAILED".equals(paymentStatusText) || "PAYMENT_FAILED".equalsIgnoreCase(eventType)) {
            payment.setStatus(PaymentStatus.FAILED);
            paymentRepository.save(payment);
            saveAuditEvent(eventId, payment, eventType, true, WebhookEventStatus.FAILED, rawPayload);
            log.info("Processed FAILED payment webhook eventId={} order={} (quota unchanged)", eventId, externalOrderId);

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("status", "FAILED");
            body.put("eventId", eventId);
            body.put("externalOrderId", externalOrderId);
            body.put("providerId", payment.getProvider().getId());
            body.put("providerName", payment.getProvider().getName());
            body.put("message", "Payment marked FAILED; provider quota unchanged");
            return new WebhookProcessResult(200, body);
        }

        // Valid, non-duplicate SUCCESS payment: lock provider, update payment, activate subscription & reset quota
        ProviderEntity provider = providerRepository.findByIdForUpdate(payment.getProvider().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Provider not found: " + payment.getProvider().getId()));

        payment.setStatus(PaymentStatus.SUCCESS);
        paymentRepository.save(payment);

        int previousLeads = provider.getLeadsReceived();
        provider.setSubscriptionStatus(SubscriptionStatus.ACTIVE);
        provider.setMonthlyQuota(properties.getDefaultMonthlyQuota());
        provider.setLeadsReceived(0);
        providerRepository.save(provider);

        saveAuditEvent(eventId, payment, eventType, true, WebhookEventStatus.PROCESSED, rawPayload);

        sseBroadcastService.publishAfterCommit("quota_reset", Map.of(
                "providerId", provider.getId(),
                "providerName", provider.getName(),
                "previousLeadsReceived", previousLeads,
                "leadsReceived", 0,
                "monthlyQuota", provider.getMonthlyQuota(),
                "subscriptionStatus", provider.getSubscriptionStatus().name(),
                "eventId", eventId,
                "timestamp", Instant.now().toString()
        ));

        log.info("Processed SUCCESS webhook eventId={} order={}: {} quota reset ({} -> 0/{})",
                eventId, externalOrderId, provider.getName(), previousLeads, provider.getMonthlyQuota());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "PROCESSED");
        body.put("eventId", eventId);
        body.put("externalOrderId", externalOrderId);
        body.put("providerId", provider.getId());
        body.put("providerName", provider.getName());
        body.put("previousLeadsReceived", previousLeads);
        body.put("leadsReceived", 0);
        body.put("monthlyQuota", provider.getMonthlyQuota());
        body.put("remainingQuota", provider.getMonthlyQuota());
        body.put("subscriptionStatus", SubscriptionStatus.ACTIVE.name());
        body.put("message", "Payment confirmed, subscription activated, and monthly quota reset to 10");
        return new WebhookProcessResult(200, body);
    }

    private String ensureUniqueRejectedEventId(String originalEventId) {
        if (!webhookEventRepository.existsByEventId(originalEventId)) {
            return originalEventId;
        }
        return "rej_" + UUID.randomUUID().toString().substring(0, 8) + "_" + originalEventId;
    }

    private void saveAuditEventSafe(
            String eventId,
            PaymentEntity payment,
            String eventType,
            boolean signatureValid,
            WebhookEventStatus status,
            String payload
    ) {
        transactionTemplate.executeWithoutResult(tx ->
                saveAuditEvent(eventId, payment, eventType, signatureValid, status, payload)
        );
    }

    private void saveAuditEvent(
            String eventId,
            PaymentEntity payment,
            String eventType,
            boolean signatureValid,
            WebhookEventStatus status,
            String payload
    ) {
        webhookEventRepository.saveAndFlush(PaymentWebhookEventEntity.builder()
                .eventId(eventId)
                .payment(payment)
                .eventType(eventType)
                .signatureValid(signatureValid)
                .status(status)
                .payload(payload)
                .build());
    }

    private String textOrDefault(JsonNode node, String field, String defaultValue) {
        JsonNode child = node.get(field);
        if (child == null || child.isNull() || child.asText().isBlank()) {
            return defaultValue;
        }
        return child.asText().trim();
    }

    @Transactional(readOnly = true)
    public PaymentEventsResponse getPaymentEvents() {
        List<PaymentEventsResponse.PaymentDto> payments = paymentRepository
                .findTop50ByOrderByCreatedAtDescWithProvider()
                .stream()
                .map(p -> new PaymentEventsResponse.PaymentDto(
                        p.getId(),
                        p.getProvider().getId(),
                        p.getProvider().getName(),
                        p.getAmount(),
                        p.getStatus(),
                        p.getExternalOrderId(),
                        p.getCreatedAt(),
                        p.getUpdatedAt()
                ))
                .toList();

        List<PaymentEventsResponse.WebhookEventDto> events = webhookEventRepository
                .findAllWithPaymentOrderByProcessedAtDesc()
                .stream()
                .map(e -> new PaymentEventsResponse.WebhookEventDto(
                        e.getId(),
                        e.getEventId(),
                        e.getPayment() != null ? e.getPayment().getId() : null,
                        e.getPayment() != null ? e.getPayment().getExternalOrderId() : null,
                        e.getPayment() != null ? e.getPayment().getProvider().getName() : null,
                        e.getEventType(),
                        Boolean.TRUE.equals(e.getSignatureValid()),
                        e.getStatus(),
                        e.getPayload(),
                        e.getProcessedAt()
                ))
                .toList();

        return new PaymentEventsResponse(payments, events);
    }
}
