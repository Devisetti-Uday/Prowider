package com.prowider.repository;

import com.prowider.entity.ProviderEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProviderRepository extends JpaRepository<ProviderEntity, Long> {

    Optional<ProviderEntity> findByName(String name);

    @Query("SELECT DISTINCT p FROM ProviderEntity p LEFT JOIN FETCH p.services ORDER BY p.id ASC")
    List<ProviderEntity> findAllWithServicesOrderByIdAsc();

    /**
     * Locks all providers linked to a given service in deterministic ascending ID order
     * to prevent deadlocks and guarantee strict monthly quota enforcement under concurrency.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM ProviderEntity p JOIN p.services s WHERE s.id = :serviceId ORDER BY p.id ASC")
    List<ProviderEntity> findByServiceIdOrderByIdForUpdate(@Param("serviceId") Long serviceId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM ProviderEntity p WHERE p.id = :id")
    Optional<ProviderEntity> findByIdForUpdate(@Param("id") Long id);
}
