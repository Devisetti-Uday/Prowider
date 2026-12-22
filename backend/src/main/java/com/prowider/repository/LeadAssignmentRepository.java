package com.prowider.repository;

import com.prowider.entity.LeadAssignmentEntity;
import com.prowider.entity.NotificationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface LeadAssignmentRepository extends JpaRepository<LeadAssignmentEntity, Long> {

    @Query("""
            SELECT la FROM LeadAssignmentEntity la
            JOIN FETCH la.lead l
            JOIN FETCH l.service s
            JOIN FETCH la.provider p
            WHERE la.notificationStatus = :status
            ORDER BY la.assignedAt DESC, la.id DESC
            """)
    List<LeadAssignmentEntity> findByNotificationStatusWithDetails(@Param("status") NotificationStatus status);

    @Query("""
            SELECT la FROM LeadAssignmentEntity la
            JOIN FETCH la.lead l
            JOIN FETCH l.service s
            JOIN FETCH la.provider p
            WHERE la.id = :id
            """)
    Optional<LeadAssignmentEntity> findByIdWithDetails(@Param("id") Long id);

    @Query(value = """
            SELECT la FROM LeadAssignmentEntity la
            JOIN FETCH la.lead l
            JOIN FETCH l.service s
            JOIN FETCH la.provider p
            WHERE p.id = :providerId
              AND (:serviceCode IS NULL OR :serviceCode = '' OR s.code = :serviceCode)
              AND (:search IS NULL OR :search = ''
                   OR LOWER(l.customerName) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(l.mobileNumber) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(l.city) LIKE LOWER(CONCAT('%', :search, '%')))
            ORDER BY la.assignedAt DESC, la.id DESC
            """,
            countQuery = """
            SELECT COUNT(la) FROM LeadAssignmentEntity la
            JOIN la.lead l
            JOIN l.service s
            JOIN la.provider p
            WHERE p.id = :providerId
              AND (:serviceCode IS NULL OR :serviceCode = '' OR s.code = :serviceCode)
              AND (:search IS NULL OR :search = ''
                   OR LOWER(l.customerName) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(l.mobileNumber) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(l.city) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<LeadAssignmentEntity> searchProviderAssignments(
            @Param("providerId") Long providerId,
            @Param("serviceCode") String serviceCode,
            @Param("search") String search,
            Pageable pageable
    );

    @Query(value = """
            SELECT la FROM LeadAssignmentEntity la
            JOIN FETCH la.lead l
            JOIN FETCH l.service s
            JOIN FETCH la.provider p
            WHERE (:serviceCode IS NULL OR :serviceCode = '' OR s.code = :serviceCode)
              AND (:search IS NULL OR :search = ''
                   OR LOWER(l.customerName) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(l.mobileNumber) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(l.city) LIKE LOWER(CONCAT('%', :search, '%')))
            ORDER BY la.assignedAt DESC, la.id DESC
            """,
            countQuery = """
            SELECT COUNT(la) FROM LeadAssignmentEntity la
            JOIN la.lead l
            JOIN l.service s
            WHERE (:serviceCode IS NULL OR :serviceCode = '' OR s.code = :serviceCode)
              AND (:search IS NULL OR :search = ''
                   OR LOWER(l.customerName) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(l.mobileNumber) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(l.city) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<LeadAssignmentEntity> searchAllAssignments(
            @Param("serviceCode") String serviceCode,
            @Param("search") String search,
            Pageable pageable
    );

    @Query("""
            SELECT la FROM LeadAssignmentEntity la
            JOIN FETCH la.provider p
            WHERE la.lead.id = :leadId
            ORDER BY la.isMandatory DESC, p.id ASC
            """)
    List<LeadAssignmentEntity> findByLeadIdWithProvider(@Param("leadId") Long leadId);

    long countByLeadId(Long leadId);

    long countByNotificationStatus(NotificationStatus status);
}
