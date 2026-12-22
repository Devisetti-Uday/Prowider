package com.prowider.controller;

import com.prowider.dto.CreateLeadRequest;
import com.prowider.dto.DashboardResponse;
import com.prowider.dto.LeadResponse;
import com.prowider.dto.ServiceDto;
import com.prowider.service.DashboardService;
import com.prowider.service.LeadAllocationService;
import com.prowider.service.SseBroadcastService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PublicApiController {

    private final DashboardService dashboardService;
    private final LeadAllocationService leadAllocationService;
    private final SseBroadcastService sseBroadcastService;

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
                "status", "UP",
                "sseClients", sseBroadcastService.activeConnectionCount()
        );
    }

    @GetMapping("/services")
    public List<ServiceDto> listServices() {
        return dashboardService.listServices();
    }

    @PostMapping("/leads")
    public ResponseEntity<LeadResponse> submitLead(@Valid @RequestBody CreateLeadRequest request) {
        LeadResponse response = leadAllocationService.createAndAllocateLead(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/dashboard")
    public DashboardResponse getDashboard(
            @RequestParam(required = false, defaultValue = "") String search,
            @RequestParam(required = false, defaultValue = "") String serviceCode,
            @RequestParam(required = false, defaultValue = "0") int page,
            @RequestParam(required = false, defaultValue = "10") int size
    ) {
        return dashboardService.getDashboard(search, serviceCode, page, size);
    }

    @GetMapping(value = "/events/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamEvents() {
        return sseBroadcastService.subscribe();
    }
}
