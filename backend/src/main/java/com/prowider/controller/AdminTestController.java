package com.prowider.controller;

import com.prowider.dto.*;
import com.prowider.service.DashboardService;
import com.prowider.service.LeadAllocationService;
import com.prowider.service.NotificationSimulationService;
import com.prowider.service.TestToolsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AdminTestController {

    private final TestToolsService testToolsService;
    private final LeadAllocationService leadAllocationService;
    private final DashboardService dashboardService;
    private final NotificationSimulationService notificationSimulationService;

    @GetMapping("/test/auth/verify")
    public Map<String, Object> verifyAdminKey() {
        return Map.of("authenticated", true, "message", "Admin key verified");
    }

    @PostMapping("/test/leads/single")
    public ResponseEntity<LeadResponse> generateSingleLead(
            @RequestParam(required = false) String serviceCode
    ) {
        LeadResponse response = testToolsService.generateSingleLead(serviceCode);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/test/leads/batch")
    public BatchTestResult generateBatchLeads(
            @RequestParam(defaultValue = "10") int count,
            @RequestParam(required = false) String serviceCode
    ) {
        return testToolsService.generateConcurrentBatch(count, serviceCode);
    }

    @PostMapping("/test/webhook/simulate")
    public ResponseEntity<WebhookSimulateResult> simulateWebhook(
            @Valid @RequestBody WebhookSimulateRequest request
    ) throws Exception {
        WebhookSimulateResult result = testToolsService.simulateWebhook(request);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/test/notification-config")
    public NotificationConfigDto getNotificationConfig() {
        return notificationSimulationService.getConfig();
    }

    @PostMapping("/test/notification-config")
    public NotificationConfigDto updateNotificationConfig(@RequestBody NotificationConfigDto config) {
        return notificationSimulationService.updateConfig(config);
    }

    @GetMapping("/leads/pending")
    public List<LeadResponse> listPendingLeads() {
        return leadAllocationService.getPendingLeads();
    }

    @PostMapping("/leads/pending/{leadId}/retry")
    public LeadResponse retryPendingLead(@PathVariable Long leadId) {
        return leadAllocationService.retryPendingAllocation(leadId);
    }

    @GetMapping("/notifications/failed")
    public List<FailedNotificationDto> listFailedNotifications() {
        return leadAllocationService.getFailedNotifications();
    }

    @PostMapping("/notifications/{assignmentId}/retry")
    public FailedNotificationDto retryNotification(@PathVariable Long assignmentId) {
        return leadAllocationService.retryNotification(assignmentId);
    }

    @PatchMapping("/providers/{id}/toggle-active")
    public Map<String, Object> toggleProviderActive(@PathVariable Long id) {
        return dashboardService.toggleProviderActive(id);
    }
}
