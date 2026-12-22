package com.prowider.service;

import com.prowider.dto.CreateLeadRequest;
import com.prowider.dto.FailedNotificationDto;
import com.prowider.dto.LeadResponse;
import com.prowider.entity.*;
import com.prowider.exception.ResourceNotFoundException;
import com.prowider.repository.LeadAssignmentRepository;
import com.prowider.repository.LeadRepository;
import com.prowider.repository.ProviderRepository;
import com.prowider.repository.ServiceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class LeadAllocationService {

    private final ServiceRepository serviceRepository;
    private final ProviderRepository providerRepository;
    private final LeadRepository leadRepository;
    private final LeadAssignmentRepository assignmentRepository;
    private final NotificationSimulationService notificationService;
    private final SseBroadcastService sseBroadcastService;

    /**
     * Atomically creates a lead and allocates it to exactly 3 distinct providers
     * using strict pessimistic row-level locking in deterministic ascending ID order.
     *
     * Lock order (deadlock-free):
     *   1. services row (by code / id)
     *   2. providers rows for that service (ORDER BY id ASC)
     */
    @Transactional
    public LeadResponse createAndAllocateLead(CreateLeadRequest request) {
        String serviceCode = request.serviceCode().trim().toUpperCase(Locale.ROOT);
        ServiceEntity service = serviceRepository.findByCodeForUpdate(serviceCode)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found: " + serviceCode));

        // Lock all providers associated with this service in deterministic ascending ID order
        List<ProviderEntity> lockedProviders = providerRepository.findByServiceIdOrderByIdForUpdate(service.getId());

        // Persist and flush immediately so the DB UNIQUE(mobile_number, service_id) constraint
        // is enforced at the database level. DataIntegrityViolationException bubbles up to
        // GlobalExceptionHandler -> HTTP 409 Conflict.
        LeadEntity lead = LeadEntity.builder()
                .customerName(request.customerName().trim())
                .mobileNumber(request.mobileNumber().trim())
                .city(request.city().trim())
                .service(service)
                .description(request.description().trim())
                .allocationStatus(AllocationStatus.PENDING_ALLOCATION)
                .build();
        lead = leadRepository.saveAndFlush(lead);

        List<LeadAssignmentEntity> assignments = allocateLocked(lead, service, lockedProviders);
        return toLeadResponse(lead, assignments);
    }

    /**
     * Retries allocation for an existing PENDING_ALLOCATION lead under the same
     * pessimistic locks used during initial submission.
     */
    @Transactional
    public LeadResponse retryPendingAllocation(Long leadId) {
        LeadEntity lead = leadRepository.findByIdWithServiceForUpdate(leadId)
                .orElseThrow(() -> new ResourceNotFoundException("Lead not found: " + leadId));

        if (lead.getAllocationStatus() == AllocationStatus.ALLOCATED) {
            List<LeadAssignmentEntity> existing = assignmentRepository.findByLeadIdWithProvider(leadId);
            return toLeadResponse(lead, existing);
        }

        if (assignmentRepository.countByLeadId(leadId) > 0) {
            throw new IllegalStateException("Lead #" + leadId + " already has assignments and cannot be re-allocated");
        }

        ServiceEntity service = serviceRepository.findByIdForUpdate(lead.getService().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Service not found for lead #" + leadId));
        List<ProviderEntity> lockedProviders = providerRepository.findByServiceIdOrderByIdForUpdate(service.getId());

        List<LeadAssignmentEntity> assignments = allocateLocked(lead, service, lockedProviders);
        return toLeadResponse(lead, assignments);
    }

    private List<LeadAssignmentEntity> allocateLocked(
            LeadEntity lead,
            ServiceEntity service,
            List<ProviderEntity> lockedProviders
    ) {
        AllocationRules.ServiceRule rule = AllocationRules.forServiceCode(service.getCode());
        Map<String, ProviderEntity> byName = lockedProviders.stream()
                .collect(Collectors.toMap(ProviderEntity::getName, Function.identity()));

        // 1. Validate mandatory providers
        List<String> mandatoryFailures = new ArrayList<>();
        List<ProviderEntity> selectedMandatory = new ArrayList<>();
        for (String mandatoryName : rule.mandatoryProviders()) {
            ProviderEntity provider = byName.get(mandatoryName);
            if (provider == null) {
                mandatoryFailures.add("Mandatory provider " + mandatoryName + " is not mapped to " + service.getName());
            } else if (!Boolean.TRUE.equals(provider.getActive())) {
                mandatoryFailures.add("Mandatory provider " + mandatoryName + " is inactive");
            } else if (provider.getLeadsReceived() >= provider.getMonthlyQuota()) {
                mandatoryFailures.add("Mandatory provider " + mandatoryName + " has exhausted monthly quota ("
                        + provider.getLeadsReceived() + "/" + provider.getMonthlyQuota() + ")");
            } else {
                selectedMandatory.add(provider);
            }
        }

        if (!mandatoryFailures.isEmpty()) {
            String reason = String.join("; ", mandatoryFailures);
            lead.setAllocationStatus(AllocationStatus.PENDING_ALLOCATION);
            lead.setPendingReason(reason);
            leadRepository.save(lead);

            sseBroadcastService.publishAfterCommit("lead_pending", Map.of(
                    "leadId", lead.getId(),
                    "serviceCode", service.getCode(),
                    "reason", reason,
                    "timestamp", Instant.now().toString()
            ));
            log.info("Lead #{} left PENDING_ALLOCATION: {}", lead.getId(), reason);
            return List.of();
        }

        // 2. Select pool providers using persistent round-robin rotation_index
        List<ProviderEntity> poolOrdered = rule.poolProviders().stream()
                .map(byName::get)
                .filter(Objects::nonNull)
                .toList();

        int poolSize = poolOrdered.size();
        int needed = rule.poolPickCount();
        long currentRotation = service.getRotationIndex() == null ? 0L : service.getRotationIndex();
        int startIndex = poolSize == 0 ? 0 : (int) (currentRotation % poolSize);

        List<ProviderEntity> selectedPool = new ArrayList<>();
        Set<Long> chosenIds = selectedMandatory.stream()
                .map(ProviderEntity::getId)
                .collect(Collectors.toCollection(HashSet::new));

        int stepsTraversed = 0;
        for (int i = 0; i < poolSize && selectedPool.size() < needed; i++) {
            int idx = (startIndex + i) % poolSize;
            ProviderEntity candidate = poolOrdered.get(idx);
            stepsTraversed++;
            if (candidate.isEligibleForLead() && chosenIds.add(candidate.getId())) {
                selectedPool.add(candidate);
            }
        }

        if (selectedPool.size() < needed) {
            String reason = String.format(
                    "Insufficient eligible pool providers for %s (required %d, available %d)",
                    service.getName(), needed, selectedPool.size()
            );
            lead.setAllocationStatus(AllocationStatus.PENDING_ALLOCATION);
            lead.setPendingReason(reason);
            leadRepository.save(lead);

            sseBroadcastService.publishAfterCommit("lead_pending", Map.of(
                    "leadId", lead.getId(),
                    "serviceCode", service.getCode(),
                    "reason", reason,
                    "timestamp", Instant.now().toString()
            ));
            log.info("Lead #{} left PENDING_ALLOCATION: {}", lead.getId(), reason);
            return List.of();
        }

        // Safety invariant: strictly 3 distinct providers per lead
        int totalChosen = selectedMandatory.size() + selectedPool.size();
        if (totalChosen != AllocationRules.TOTAL_PROVIDERS_PER_LEAD || chosenIds.size() != AllocationRules.TOTAL_PROVIDERS_PER_LEAD) {
            throw new IllegalStateException("Allocation invariant violated: expected 3 distinct providers, got " + totalChosen);
        }

        // 3. Advance persistent rotation_index atomically
        service.setRotationIndex(currentRotation + stepsTraversed);
        serviceRepository.save(service);

        // 4. Mark lead ALLOCATED and atomically increment leads_received for all 3 chosen providers
        lead.setAllocationStatus(AllocationStatus.ALLOCATED);
        lead.setPendingReason(null);
        leadRepository.save(lead);

        List<LeadAssignmentEntity> assignments = new ArrayList<>(3);
        for (ProviderEntity p : selectedMandatory) {
            p.setLeadsReceived(p.getLeadsReceived() + 1);
            providerRepository.save(p);
            assignments.add(LeadAssignmentEntity.builder()
                    .lead(lead)
                    .provider(p)
                    .isMandatory(true)
                    .notificationStatus(NotificationStatus.PENDING)
                    .retryCount(0)
                    .build());
        }
        for (ProviderEntity p : selectedPool) {
            p.setLeadsReceived(p.getLeadsReceived() + 1);
            providerRepository.save(p);
            assignments.add(LeadAssignmentEntity.builder()
                    .lead(lead)
                    .provider(p)
                    .isMandatory(false)
                    .notificationStatus(NotificationStatus.PENDING)
                    .retryCount(0)
                    .build());
        }

        assignments = assignmentRepository.saveAllAndFlush(assignments);

        // 5. Simulate email notifications AFTER saving lead + 3 assignments.
        // Failure never rolls back the lead or its assignments.
        boolean forceFailThisLead = notificationService.consumeFailNextLeadFlag();
        for (LeadAssignmentEntity assignment : assignments) {
            try {
                NotificationSimulationService.SendResult result =
                        notificationService.sendLeadEmail(lead, assignment.getProvider(), forceFailThisLead);
                if (result.success()) {
                    assignment.setNotificationStatus(NotificationStatus.SENT);
                    assignment.setNotificationError(null);
                } else {
                    assignment.setNotificationStatus(NotificationStatus.FAILED);
                    assignment.setNotificationError(result.errorMessage());
                }
            } catch (Exception ex) {
                assignment.setNotificationStatus(NotificationStatus.FAILED);
                assignment.setNotificationError("Unexpected notification error: " + ex.getMessage());
            }
        }
        assignmentRepository.saveAll(assignments);

        List<String> providerNames = assignments.stream()
                .map(a -> a.getProvider().getName())
                .toList();

        sseBroadcastService.publishAfterCommit("lead_allocated", Map.of(
                "leadId", lead.getId(),
                "serviceCode", service.getCode(),
                "providers", providerNames,
                "rotationIndex", service.getRotationIndex(),
                "timestamp", Instant.now().toString()
        ));

        log.info("Lead #{} [{}] ALLOCATED to {} (rotationIndex={})",
                lead.getId(), service.getCode(), providerNames, service.getRotationIndex());
        return assignments;
    }

    @Transactional(readOnly = true)
    public List<LeadResponse> getPendingLeads() {
        return leadRepository.findByAllocationStatusWithService(AllocationStatus.PENDING_ALLOCATION)
                .stream()
                .map(lead -> toLeadResponse(lead, List.of()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FailedNotificationDto> getFailedNotifications() {
        return assignmentRepository.findByNotificationStatusWithDetails(NotificationStatus.FAILED)
                .stream()
                .map(this::toFailedNotificationDto)
                .toList();
    }

    /**
     * Retries email notification ONLY for an existing FAILED assignment.
     * Never creates duplicate lead_assignments.
     */
    @Transactional
    public FailedNotificationDto retryNotification(Long assignmentId) {
        LeadAssignmentEntity assignment = assignmentRepository.findByIdWithDetails(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Assignment not found: " + assignmentId));

        if (assignment.getNotificationStatus() != NotificationStatus.FAILED) {
            return toFailedNotificationDto(assignment);
        }

        assignment.setRetryCount(assignment.getRetryCount() + 1);
        NotificationSimulationService.SendResult result =
                notificationService.sendLeadEmail(assignment.getLead(), assignment.getProvider(), false);

        if (result.success()) {
            assignment.setNotificationStatus(NotificationStatus.SENT);
            assignment.setNotificationError(null);
        } else {
            assignment.setNotificationStatus(NotificationStatus.FAILED);
            assignment.setNotificationError(result.errorMessage());
        }
        assignmentRepository.save(assignment);

        sseBroadcastService.publishAfterCommit("notification_updated", Map.of(
                "assignmentId", assignment.getId(),
                "leadId", assignment.getLead().getId(),
                "providerId", assignment.getProvider().getId(),
                "notificationStatus", assignment.getNotificationStatus().name(),
                "timestamp", Instant.now().toString()
        ));

        return toFailedNotificationDto(assignment);
    }

    private FailedNotificationDto toFailedNotificationDto(LeadAssignmentEntity a) {
        return new FailedNotificationDto(
                a.getId(),
                a.getLead().getId(),
                a.getLead().getCustomerName(),
                a.getLead().getMobileNumber(),
                a.getLead().getService().getCode(),
                a.getLead().getService().getName(),
                a.getProvider().getId(),
                a.getProvider().getName(),
                a.getProvider().getEmail(),
                Boolean.TRUE.equals(a.getIsMandatory()),
                a.getNotificationStatus(),
                a.getNotificationError(),
                a.getRetryCount(),
                a.getAssignedAt()
        );
    }

    public static LeadResponse toLeadResponse(LeadEntity lead, List<LeadAssignmentEntity> assignments) {
        List<LeadResponse.AssignedProviderSummary> summaries = assignments.stream()
                .map(a -> new LeadResponse.AssignedProviderSummary(
                        a.getId(),
                        a.getProvider().getId(),
                        a.getProvider().getName(),
                        Boolean.TRUE.equals(a.getIsMandatory()),
                        a.getNotificationStatus(),
                        a.getNotificationError(),
                        a.getRetryCount(),
                        a.getAssignedAt()
                ))
                .toList();

        return new LeadResponse(
                lead.getId(),
                lead.getCustomerName(),
                lead.getMobileNumber(),
                lead.getCity(),
                lead.getService().getCode(),
                lead.getService().getName(),
                lead.getDescription(),
                lead.getAllocationStatus(),
                lead.getPendingReason(),
                lead.getCreatedAt(),
                summaries
        );
    }
}
