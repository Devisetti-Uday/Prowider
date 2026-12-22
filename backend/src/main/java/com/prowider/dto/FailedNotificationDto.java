package com.prowider.dto;

import com.prowider.entity.NotificationStatus;

import java.time.Instant;

public record FailedNotificationDto(
        Long assignmentId,
        Long leadId,
        String customerName,
        String mobileNumber,
        String serviceCode,
        String serviceName,
        Long providerId,
        String providerName,
        String providerEmail,
        boolean isMandatory,
        NotificationStatus notificationStatus,
        String notificationError,
        int retryCount,
        Instant assignedAt
) {}
