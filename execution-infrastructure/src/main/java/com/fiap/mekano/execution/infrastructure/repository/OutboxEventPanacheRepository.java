package com.fiap.mekano.execution.infrastructure.repository;

import com.fiap.mekano.execution.infrastructure.entity.OutboxEventEntity;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Repositório Panache de {@code outbox_events}.
 */
@ApplicationScoped
public class OutboxEventPanacheRepository implements PanacheRepository<OutboxEventEntity> {
}
