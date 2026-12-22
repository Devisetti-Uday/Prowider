package com.prowider.service;

import java.util.List;
import java.util.Map;

/**
 * Business rules for Prowider automatic lead distribution.
 * Every allocated lead must be assigned to exactly 3 distinct providers.
 */
public final class AllocationRules {

    public static final int TOTAL_PROVIDERS_PER_LEAD = 3;

    public record ServiceRule(
            String serviceCode,
            List<String> mandatoryProviders,
            List<String> poolProviders,
            int poolPickCount
    ) {}

    private static final Map<String, ServiceRule> RULES = Map.of(
            "SERVICE_1", new ServiceRule(
                    "SERVICE_1",
                    List.of("Provider 1"),
                    List.of("Provider 2", "Provider 3", "Provider 4"),
                    2
            ),
            "SERVICE_2", new ServiceRule(
                    "SERVICE_2",
                    List.of("Provider 5"),
                    List.of("Provider 6", "Provider 7", "Provider 8"),
                    2
            ),
            "SERVICE_3", new ServiceRule(
                    "SERVICE_3",
                    List.of("Provider 1", "Provider 4"),
                    List.of("Provider 2", "Provider 3", "Provider 5", "Provider 6", "Provider 7", "Provider 8"),
                    1
            )
    );

    private AllocationRules() {}

    public static ServiceRule forServiceCode(String code) {
        ServiceRule rule = RULES.get(code);
        if (rule == null) {
            throw new IllegalArgumentException("Unsupported service code: " + code);
        }
        return rule;
    }
}
