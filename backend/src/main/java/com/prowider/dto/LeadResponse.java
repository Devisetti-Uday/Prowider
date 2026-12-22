package com.prowider.dto;

import com.prowider.entity.AllocationStatus;
import com.prowider.entity.NotificationStatus;

import java.time.Instant;
import java.util.List;

public record LeadResponse(
        Long id,
        String customerName,
        String mobileNumber,
        String city,
        String serviceCode,
        String serviceName,
        String description,
        AllocationStatus allocationStatus,
        String pendingReason,
        Instant createdAt,
        List<AssignedProviderSummary> assignments
) {
    public record AssignedProviderSummary(
            Long assignmentId,
            Long providerId,
            String providerName,
            boolean isMandatory,
            NotificationStatus notificationStatus,
            String notificationError,
            int retryCount,
            Instant assignedAt
    ) {}
}
