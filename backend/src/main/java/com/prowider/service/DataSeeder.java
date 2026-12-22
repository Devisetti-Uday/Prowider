package com.prowider.service;

import com.prowider.entity.ProviderEntity;
import com.prowider.entity.ServiceEntity;
import com.prowider.entity.SubscriptionStatus;
import com.prowider.repository.ProviderRepository;
import com.prowider.repository.ServiceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Ensures idempotent initial seed data exists on every startup,
 * complementing the Flyway V2 migration.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DataSeeder implements ApplicationRunner {

    private final ServiceRepository serviceRepository;
    private final ProviderRepository providerRepository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        ServiceEntity s1 = ensureService("SERVICE_1", "Service 1");
        ServiceEntity s2 = ensureService("SERVICE_2", "Service 2");
        ServiceEntity s3 = ensureService("SERVICE_3", "Service 3");

        Map<String, List<ServiceEntity>> mapping = Map.of(
                "Provider 1", List.of(s1, s3),
                "Provider 2", List.of(s1, s3),
                "Provider 3", List.of(s1, s3),
                "Provider 4", List.of(s1, s3),
                "Provider 5", List.of(s2, s3),
                "Provider 6", List.of(s2, s3),
                "Provider 7", List.of(s2, s3),
                "Provider 8", List.of(s2, s3)
        );

        for (int i = 1; i <= 8; i++) {
            String name = "Provider " + i;
            String email = "provider" + i + "@prowider.example";
            List<ServiceEntity> expectedServices = mapping.get(name);
            ProviderEntity provider = providerRepository.findByName(name)
                    .orElseGet(() -> providerRepository.save(ProviderEntity.builder()
                            .name(name)
                            .email(email)
                            .monthlyQuota(10)
                            .leadsReceived(0)
                            .active(true)
                            .subscriptionStatus(SubscriptionStatus.ACTIVE)
                            .build()));

            boolean changed = false;
            for (ServiceEntity svc : expectedServices) {
                boolean present = provider.getServices().stream()
                        .anyMatch(existing -> existing.getCode().equals(svc.getCode()));
                if (!present) {
                    provider.getServices().add(svc);
                    changed = true;
                }
            }
            if (changed) {
                providerRepository.save(provider);
            }
        }
        log.info("Prowider seed verification complete: 3 services, 8 providers.");
    }

    private ServiceEntity ensureService(String code, String name) {
        return serviceRepository.findByCode(code)
                .orElseGet(() -> serviceRepository.save(ServiceEntity.builder()
                        .code(code)
                        .name(name)
                        .rotationIndex(0L)
                        .build()));
    }
}
