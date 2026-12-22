package com.prowider.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.prowider.dto.*;
import com.prowider.entity.AllocationStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

@Service
@RequiredArgsConstructor
@Slf4j
public class TestToolsService {

    private static final String[] FIRST_NAMES = {
            "Aarav", "Priya", "Rohan", "Ananya", "Vikram", "Sneha",
            "Karthik", "Meera", "Arjun", "Divya", "Siddharth", "Neha"
    };
    private static final String[] LAST_NAMES = {
            "Sharma", "Patel", "Reddy", "Nair", "Iyer", "Verma",
            "Kulkarni", "Menon", "Gupta", "Joshi", "Rao", "Singh"
    };
    private static final String[] CITIES = {
            "Bengaluru", "Mumbai", "Hyderabad", "Chennai", "Pune",
            "Delhi", "Kochi", "Ahmedabad", "Kolkata", "Jaipur"
    };
    private static final String[] SERVICE_CODES = {"SERVICE_1", "SERVICE_2", "SERVICE_3"};
    private static final String[] DESCRIPTIONS = {
            "Need immediate on-site consultation and detailed quote for upcoming project.",
            "Looking for a certified service provider available this week for installation.",
            "Requesting recurring monthly maintenance package with SLA support.",
            "Urgent repair and diagnostic check required at commercial premises."
    };

    private static final AtomicLong MOBILE_SEQ = new AtomicLong(System.currentTimeMillis() % 1_000_000L);

    private final LeadAllocationService leadAllocationService;
    private final SubscriptionWebhookService subscriptionWebhookService;
    private final HmacSignatureService signatureService;
    private final ObjectMapper objectMapper;

    // Tracks last processed webhook event/order per provider to make duplicate-webhook testing one-click
    private final Map<Long, LastWebhookRef> lastSuccessfulWebhookByProvider = new ConcurrentHashMap<>();

    private record LastWebhookRef(String eventId, String externalOrderId) {}

    public LeadResponse generateSingleLead(String optionalServiceCode) {
        CreateLeadRequest req = buildRandomLeadRequest(optionalServiceCode);
        return leadAllocationService.createAndAllocateLead(req);
    }

    /**
     * Launches `count` concurrent threads simultaneously using a CountDownLatch barrier
     * so all requests contend on the real PostgreSQL transaction + pessimistic locks.
     */
    public BatchTestResult generateConcurrentBatch(int count, String optionalServiceCode) {
        int safeCount = Math.max(1, Math.min(100, count));
        long startNanos = System.nanoTime();

        List<CreateLeadRequest> requests = new ArrayList<>(safeCount);
        for (int i = 0; i < safeCount; i++) {
            String svc = (optionalServiceCode != null && !optionalServiceCode.isBlank())
                    ? optionalServiceCode.trim().toUpperCase(Locale.ROOT)
                    : SERVICE_CODES[i % SERVICE_CODES.length];
            requests.add(buildRandomLeadRequest(svc));
        }

        ExecutorService executor = Executors.newFixedThreadPool(Math.min(safeCount, 25));
        CountDownLatch ready = new CountDownLatch(safeCount);
        CountDownLatch fire = new CountDownLatch(1);
        List<BatchTestResult.LeadOutcome> outcomes = Collections.synchronizedList(new ArrayList<>(safeCount));

        AtomicInteger allocated = new AtomicInteger();
        AtomicInteger pending = new AtomicInteger();
        AtomicInteger duplicateRejected = new AtomicInteger();
        AtomicInteger errors = new AtomicInteger();

        List<Future<?>> futures = new ArrayList<>(safeCount);
        for (int i = 0; i < safeCount; i++) {
            final int idx = i + 1;
            final CreateLeadRequest req = requests.get(i);
            futures.add(executor.submit(() -> {
                ready.countDown();
                try {
                    fire.await(5, TimeUnit.SECONDS);
                    LeadResponse res = leadAllocationService.createAndAllocateLead(req);
                    if (res.allocationStatus() == AllocationStatus.ALLOCATED) {
                        allocated.incrementAndGet();
                        outcomes.add(new BatchTestResult.LeadOutcome(
                                idx,
                                "ALLOCATED",
                                res.id(),
                                res.serviceCode(),
                                res.mobileNumber(),
                                res.assignments().stream().map(LeadResponse.AssignedProviderSummary::providerName).toList(),
                                "Allocated to 3 providers"
                        ));
                    } else {
                        pending.incrementAndGet();
                        outcomes.add(new BatchTestResult.LeadOutcome(
                                idx,
                                "PENDING_ALLOCATION",
                                res.id(),
                                res.serviceCode(),
                                res.mobileNumber(),
                                List.of(),
                                res.pendingReason()
                        ));
                    }
                } catch (DataIntegrityViolationException dup) {
                    duplicateRejected.incrementAndGet();
                    outcomes.add(new BatchTestResult.LeadOutcome(
                            idx, "DUPLICATE_REJECTED", null, req.serviceCode(), req.mobileNumber(),
                            List.of(), "Rejected by DB UNIQUE(mobile_number, service_id)"
                    ));
                } catch (Exception ex) {
                    errors.incrementAndGet();
                    outcomes.add(new BatchTestResult.LeadOutcome(
                            idx, "ERROR", null, req.serviceCode(), req.mobileNumber(),
                            List.of(), ex.getMessage()
                    ));
                }
            }));
        }

        try {
            ready.await(5, TimeUnit.SECONDS);
            fire.countDown(); // Release all threads simultaneously!
            for (Future<?> f : futures) {
                f.get(30, TimeUnit.SECONDS);
            }
        } catch (Exception ex) {
            log.error("Batch execution interrupted or timed out", ex);
        } finally {
            executor.shutdownNow();
        }

        outcomes.sort(Comparator.comparingInt(BatchTestResult.LeadOutcome::index));
        long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);

        return new BatchTestResult(
                safeCount,
                allocated.get(),
                pending.get(),
                duplicateRejected.get(),
                errors.get(),
                durationMs,
                outcomes
        );
    }

    /**
     * Simulates webhook callbacks through the EXACT HMAC-SHA256 verification and
     * idempotency pipeline used by external payment gateways.
     */
    public WebhookSimulateResult simulateWebhook(WebhookSimulateRequest request) throws Exception {
        String scenario = request.scenario().trim().toLowerCase(Locale.ROOT);
        long providerId = request.providerId();

        return switch (scenario) {
            case "payment-success" -> {
                SubscribeResponse sub = createSubIfNeeded(request);
                String eventId = request.eventId() != null && !request.eventId().isBlank()
                        ? request.eventId()
                        : "evt_succ_" + UUID.randomUUID().toString().substring(0, 12);
                String payload = buildPayloadJson(eventId, "PAYMENT_SUCCESS", sub.externalOrderId(), "SUCCESS", providerId);
                String sig = signatureService.computeSignature(payload);
                SubscriptionWebhookService.WebhookProcessResult res = subscriptionWebhookService.processWebhook(payload, sig);
                if (res.httpStatus() == 200 && "PROCESSED".equals(res.body().get("status"))) {
                    lastSuccessfulWebhookByProvider.put(providerId, new LastWebhookRef(eventId, sub.externalOrderId()));
                }
                yield new WebhookSimulateResult(
                        scenario, res.httpStatus(), eventId, sub.externalOrderId(), sig, true,
                        res.body(), null,
                        "Signed PAYMENT_SUCCESS webhook dispatched and processed"
                );
            }
            case "payment-failed" -> {
                SubscribeResponse sub = createSubIfNeeded(request);
                String eventId = "evt_fail_" + UUID.randomUUID().toString().substring(0, 12);
                String payload = buildPayloadJson(eventId, "PAYMENT_FAILED", sub.externalOrderId(), "FAILED", providerId);
                String sig = signatureService.computeSignature(payload);
                SubscriptionWebhookService.WebhookProcessResult res = subscriptionWebhookService.processWebhook(payload, sig);
                yield new WebhookSimulateResult(
                        scenario, res.httpStatus(), eventId, sub.externalOrderId(), sig, true,
                        res.body(), null,
                        "Signed PAYMENT_FAILED webhook dispatched; quota unchanged"
                );
            }
            case "duplicate-webhook" -> {
                LastWebhookRef ref = lastSuccessfulWebhookByProvider.get(providerId);
                Map<String, Object> firstAttempt = null;
                String eventId;
                String externalOrderId;
                if (request.eventId() != null && !request.eventId().isBlank()
                        && request.externalOrderId() != null && !request.externalOrderId().isBlank()) {
                    eventId = request.eventId();
                    externalOrderId = request.externalOrderId();
                } else if (ref != null) {
                    eventId = ref.eventId();
                    externalOrderId = ref.externalOrderId();
                } else {
                    // Create & process once first, then replay exact same eventId
                    SubscribeResponse sub = createSubIfNeeded(request);
                    eventId = "evt_dup_" + UUID.randomUUID().toString().substring(0, 12);
                    externalOrderId = sub.externalOrderId();
                    String firstPayload = buildPayloadJson(eventId, "PAYMENT_SUCCESS", externalOrderId, "SUCCESS", providerId);
                    String firstSig = signatureService.computeSignature(firstPayload);
                    firstAttempt = subscriptionWebhookService.processWebhook(firstPayload, firstSig).body();
                    lastSuccessfulWebhookByProvider.put(providerId, new LastWebhookRef(eventId, externalOrderId));
                }
                String payload = buildPayloadJson(eventId, "PAYMENT_SUCCESS", externalOrderId, "SUCCESS", providerId);
                String sig = signatureService.computeSignature(payload);
                SubscriptionWebhookService.WebhookProcessResult res = subscriptionWebhookService.processWebhook(payload, sig);
                yield new WebhookSimulateResult(
                        scenario, res.httpStatus(), eventId, externalOrderId, sig, true,
                        res.body(), firstAttempt,
                        "Replayed identical eventId; server returned DUPLICATE without resetting quota again"
                );
            }
            case "invalid-signature" -> {
                SubscribeResponse sub = createSubIfNeeded(request);
                String eventId = "evt_bad_" + UUID.randomUUID().toString().substring(0, 12);
                String payload = buildPayloadJson(eventId, "PAYMENT_SUCCESS", sub.externalOrderId(), "SUCCESS", providerId);
                String corruptedSig = "deadbeef" + signatureService.computeSignature(payload).substring(8);
                SubscriptionWebhookService.WebhookProcessResult res = subscriptionWebhookService.processWebhook(payload, corruptedSig);
                yield new WebhookSimulateResult(
                        scenario, res.httpStatus(), eventId, sub.externalOrderId(), corruptedSig, false,
                        res.body(), null,
                        "Intentionally corrupted HMAC signature rejected with 401 and audit-logged"
                );
            }
            default -> throw new IllegalArgumentException(
                    "Unknown scenario: " + scenario + ". Use payment-success, payment-failed, duplicate-webhook, or invalid-signature."
            );
        };
    }

    private SubscribeResponse createSubIfNeeded(WebhookSimulateRequest request) {
        return subscriptionWebhookService.subscribe(new SubscribeRequest(request.providerId(), request.amount()));
    }

    private String buildPayloadJson(String eventId, String eventType, String orderId, String status, Long providerId) throws Exception {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("eventId", eventId);
        map.put("eventType", eventType);
        map.put("externalOrderId", orderId);
        map.put("providerId", providerId);
        map.put("status", status);
        map.put("timestamp", Instant.now().toString());
        return objectMapper.writeValueAsString(map);
    }

    private CreateLeadRequest buildRandomLeadRequest(String optionalServiceCode) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String name = FIRST_NAMES[rng.nextInt(FIRST_NAMES.length)] + " " + LAST_NAMES[rng.nextInt(LAST_NAMES.length)];
        String city = CITIES[rng.nextInt(CITIES.length)];
        String svc = (optionalServiceCode != null && !optionalServiceCode.isBlank())
                ? optionalServiceCode.trim().toUpperCase(Locale.ROOT)
                : SERVICE_CODES[rng.nextInt(SERVICE_CODES.length)];
        String desc = DESCRIPTIONS[rng.nextInt(DESCRIPTIONS.length)];
        // Unique 10-digit Indian-style test mobile number
        long seq = MOBILE_SEQ.incrementAndGet() % 1_000_000L;
        int prefix = 6 + rng.nextInt(4); // 6, 7, 8, 9
        String mobile = String.format("%d%03d%06d", prefix, rng.nextInt(1000), seq);
        return new CreateLeadRequest(name, mobile, city, svc, desc);
    }
}
