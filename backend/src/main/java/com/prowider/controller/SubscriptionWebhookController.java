package com.prowider.controller;

import com.prowider.dto.PaymentEventsResponse;
import com.prowider.dto.SubscribeRequest;
import com.prowider.dto.SubscribeResponse;
import com.prowider.service.SubscriptionWebhookService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class SubscriptionWebhookController {

    private final SubscriptionWebhookService subscriptionWebhookService;

    @PostMapping("/subscribe")
    public ResponseEntity<SubscribeResponse> subscribe(@Valid @RequestBody SubscribeRequest request) {
        SubscribeResponse response = subscriptionWebhookService.subscribe(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/webhook/payment-success")
    public ResponseEntity<Map<String, Object>> paymentWebhook(
            @RequestBody String rawPayload,
            @RequestHeader(value = "X-Webhook-Signature", required = false) String signature
    ) {
        SubscriptionWebhookService.WebhookProcessResult result =
                subscriptionWebhookService.processWebhook(rawPayload, signature);
        return ResponseEntity.status(result.httpStatus()).body(result.body());
    }

    @GetMapping("/payments/events")
    public PaymentEventsResponse getPaymentEvents() {
        return subscriptionWebhookService.getPaymentEvents();
    }
}
