package com.prowider.dto;

import java.util.List;

public record BatchTestResult(
        int requested,
        int allocated,
        int pending,
        int duplicateRejected,
        int errors,
        long durationMs,
        List<LeadOutcome> outcomes
) {
    public record LeadOutcome(
            int index,
            String status,
            Long leadId,
            String serviceCode,
            String mobileNumber,
            List<String> assignedProviders,
            String message
    ) {}
}
