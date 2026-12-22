package com.prowider.repository;

import com.prowider.entity.PaymentEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<PaymentEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PaymentEntity p JOIN FETCH p.provider WHERE p.externalOrderId = :orderId")
    Optional<PaymentEntity> findByExternalOrderIdWithProviderForUpdate(@Param("orderId") String orderId);

    @Query("SELECT p FROM PaymentEntity p JOIN FETCH p.provider ORDER BY p.createdAt DESC, p.id DESC")
    List<PaymentEntity> findTop50ByOrderByCreatedAtDescWithProvider();

    Optional<PaymentEntity> findByExternalOrderId(String externalOrderId);
}
