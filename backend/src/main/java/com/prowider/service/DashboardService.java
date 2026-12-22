package com.prowider.service;

import com.prowider.dto.DashboardResponse;
import com.prowider.dto.ServiceDto;
import com.prowider.entity.AllocationStatus;
import com.prowider.entity.LeadAssignmentEntity;
import com.prowider.entity.NotificationStatus;
import com.prowider.entity.ProviderEntity;
import com.prowider.entity.ServiceEntity;
import com.prowider.exception.ResourceNotFoundException;
import com.prowider.repository.LeadAssignmentRepository;
import com.prowider.repository.LeadRepository;
import com.prowider.repository.ProviderRepository;
import com.prowider.repository.ServiceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private final ServiceRepository serviceRepository;
    private final ProviderRepository providerRepository;
    private final LeadRepository leadRepository;
    private final LeadAssignmentRepository assignmentRepository;
    private final SseBroadcastService sseBroadcastService;

    @Transactional(readOnly = true)
    public List<ServiceDto> listServices() {
        return serviceRepository.findAllByOrderByIdAsc()
                .stream()
                .map(s -> new ServiceDto(s.getId(), s.getCode(), s.getName(), s.getRotationIndex()))
                .toList();
    }

    @Transactional(readOnly = true)
    public DashboardResponse getDashboard(String search, String serviceCode, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(50, size));
        String cleanSearch = search == null ? "" : search.trim();
        String cleanService = serviceCode == null ? "" : serviceCode.trim().toUpperCase();

        List<ProviderEntity> providers = providerRepository.findAllWithServicesOrderByIdAsc();
        PageRequest pageable = PageRequest.of(safePage, safeSize);

        int activeCount = 0;
        int totalCapacity = 0;
        int totalReceived = 0;
        int totalRemaining = 0;

        List<DashboardResponse.ProviderDashboardDto> providerDtos = new java.util.ArrayList<>(providers.size());
        for (ProviderEntity provider : providers) {
            if (Boolean.TRUE.equals(provider.getActive())) {
                activeCount++;
            }
            totalCapacity += provider.getMonthlyQuota();
            totalReceived += provider.getLeadsReceived();
            totalRemaining += provider.getRemainingQuota();

            Page<LeadAssignmentEntity> leadPage = assignmentRepository.searchProviderAssignments(
                    provider.getId(), cleanService, cleanSearch, pageable
            );

            List<String> serviceNames = provider.getServices().stream()
                    .map(ServiceEntity::getName)
                    .toList();
            List<String> serviceCodes = provider.getServices().stream()
                    .map(ServiceEntity::getCode)
                    .toList();

            List<DashboardResponse.ProviderLeadItemDto> items = leadPage.getContent().stream()
                    .map(a -> new DashboardResponse.ProviderLeadItemDto(
                            a.getId(),
                            a.getLead().getId(),
                            a.getLead().getCustomerName(),
                            a.getLead().getMobileNumber(),
                            a.getLead().getCity(),
                            a.getLead().getService().getCode(),
                            a.getLead().getService().getName(),
                            a.getLead().getDescription(),
                            Boolean.TRUE.equals(a.getIsMandatory()),
                            a.getNotificationStatus(),
                            a.getNotificationError(),
                            a.getRetryCount(),
                            a.getAssignedAt(),
                            a.getLead().getCreatedAt()
                    ))
                    .toList();

            providerDtos.add(new DashboardResponse.ProviderDashboardDto(
                    provider.getId(),
                    provider.getName(),
                    provider.getEmail(),
                    serviceNames,
                    serviceCodes,
                    provider.getMonthlyQuota(),
                    provider.getLeadsReceived(),
                    provider.getRemainingQuota(),
                    Boolean.TRUE.equals(provider.getActive()),
                    provider.getSubscriptionStatus(),
                    leadPage.getTotalElements(),
                    leadPage.getTotalPages(),
                    items
            ));
        }

        long pendingCount = leadRepository.countByAllocationStatus(AllocationStatus.PENDING_ALLOCATION);
        long failedNotifications = assignmentRepository.countByNotificationStatus(NotificationStatus.FAILED);

        DashboardResponse.DashboardSummary summary = new DashboardResponse.DashboardSummary(
                providers.size(),
                activeCount,
                totalCapacity,
                totalReceived,
                totalRemaining,
                pendingCount,
                failedNotifications
        );

        return new DashboardResponse(
                summary,
                providerDtos,
                safePage,
                safeSize,
                cleanSearch,
                cleanService,
                Instant.now()
        );
    }

    @Transactional
    public Map<String, Object> toggleProviderActive(Long providerId) {
        ProviderEntity provider = providerRepository.findByIdForUpdate(providerId)
                .orElseThrow(() -> new ResourceNotFoundException("Provider not found: " + providerId));

        boolean newState = !Boolean.TRUE.equals(provider.getActive());
        provider.setActive(newState);
        providerRepository.save(provider);

        sseBroadcastService.publishAfterCommit("provider_status_changed", Map.of(
                "providerId", provider.getId(),
                "providerName", provider.getName(),
                "active", newState,
                "timestamp", Instant.now().toString()
        ));

        return Map.of(
                "id", provider.getId(),
                "name", provider.getName(),
                "active", newState,
                "leadsReceived", provider.getLeadsReceived(),
                "monthlyQuota", provider.getMonthlyQuota(),
                "remainingQuota", provider.getRemainingQuota(),
                "subscriptionStatus", provider.getSubscriptionStatus().name()
        );
    }
}
