package com.prowider.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

@Getter
@Setter
@ConfigurationProperties(prefix = "prowider")
public class AppProperties {
    private String webhookSecret = "prowider-dev-webhook-secret-change-me";
    private String adminTestKey = "prowider-admin-test-key";
    private String corsAllowedOrigins = "http://localhost:3000,http://127.0.0.1:3000";
    private int defaultMonthlyQuota = 10;
    private BigDecimal defaultSubscriptionAmount = new BigDecimal("999.00");

    public List<String> allowedOriginsList() {
        return Arrays.stream(corsAllowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
