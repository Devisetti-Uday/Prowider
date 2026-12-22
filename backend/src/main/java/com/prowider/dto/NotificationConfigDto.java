package com.prowider.dto;

public record NotificationConfigDto(
        boolean failNextLead,
        int failureRatePercent
) {}
