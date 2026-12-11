package ir.ArkByte.hamyar.video.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.video.domain.JaasWebhookEvent;

/** Persistence access for the verified JaaS webhook inbox (table {@code jaas_webhook_events}). */
@Repository
public interface JaasWebhookEventRepository extends JpaRepository<JaasWebhookEvent, Long> {

    /** The row of one delivery ({@code uq_jaas_events_idempotency} guarantees a single one). */
    Optional<JaasWebhookEvent> findByIdempotencyKey(String idempotencyKey);

    boolean existsByIdempotencyKey(String idempotencyKey);

    long countByIdempotencyKey(String idempotencyKey);
}
