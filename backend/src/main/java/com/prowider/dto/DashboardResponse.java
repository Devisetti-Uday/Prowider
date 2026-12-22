package com.prowider.dto;

import com.prowider.entity.NotificationStatus;
import com.prowider.entity.SubscriptionStatus;

import java.time.Instant;
import java.util.List;

public record DashboardResponse(
        DashboardSummary summary,
        List<ProviderDashboardDto> providers,
        int page,
        int size,
        String search,
        String serviceCode,
        Instant generatedAt
) {
    public record DashboardSummary(
            int totalProviders,
            int activeProviders,
            int totalMonthlyCapacity,
            int totalLeadsReceived,
            int totalRemainingQuota,
            long pendingAllocations,
            long failedNotifications
    ) {}

    public record ProviderDashboardDto(
            Long id,
            String name,
            String email,
            List<String> servicesOffered,
            List<String> serviceCodes,
            int monthlyQuota,
            int leadsReceived,
            int remainingQuota,
            boolean active,
            SubscriptionStatus subscriptionStatus,
            long totalMatchingLeads,
            int totalPages,
            List<ProviderLeadItemDto> leads
    ) {}

    public record ProviderLeadItemDto(
            Long assignmentId,
            Long leadId,
            String customerName,
            String mobileNumber,
            String city,
            String serviceCode,
            String serviceName,
            String description,
            boolean isMandatory,
            NotificationStatus notificationStatus,
            String notificationError,
            int retryCount,
            Instant assignedAt,
            Instant leadCreatedAt
    ) {}
}
