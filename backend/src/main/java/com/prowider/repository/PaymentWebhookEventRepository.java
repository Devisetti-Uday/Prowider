package com.prowider.repository;

import com.prowider.entity.PaymentWebhookEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface PaymentWebhookEventRepository extends JpaRepository<PaymentWebhookEventEntity, Long> {

    Optional<PaymentWebhookEventEntity> findByEventId(String eventId);

    boolean existsByEventId(String eventId);

    @Query("SELECT e FROM PaymentWebhookEventEntity e LEFT JOIN FETCH e.payment p LEFT JOIN FETCH p.provider ORDER BY e.processedAt DESC, e.id DESC")
    List<PaymentWebhookEventEntity> findAllWithPaymentOrderByProcessedAtDesc();
}
