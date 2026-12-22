package com.prowider.repository;

import com.prowider.entity.AllocationStatus;
import com.prowider.entity.LeadEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface LeadRepository extends JpaRepository<LeadEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM LeadEntity l JOIN FETCH l.service WHERE l.id = :id")
    Optional<LeadEntity> findByIdWithServiceForUpdate(@Param("id") Long id);

    @Query("SELECT l FROM LeadEntity l JOIN FETCH l.service WHERE l.allocationStatus = :status ORDER BY l.createdAt ASC, l.id ASC")
    List<LeadEntity> findByAllocationStatusWithService(@Param("status") AllocationStatus status);

    long countByAllocationStatus(AllocationStatus status);

    @Query("SELECT COUNT(l) FROM LeadEntity l WHERE l.mobileNumber = :mobileNumber AND l.service.id = :serviceId")
    long countByMobileAndService(@Param("mobileNumber") String mobileNumber, @Param("serviceId") Long serviceId);
}
