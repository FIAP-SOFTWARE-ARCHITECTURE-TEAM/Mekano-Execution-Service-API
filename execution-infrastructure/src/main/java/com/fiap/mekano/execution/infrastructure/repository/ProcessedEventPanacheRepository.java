package com.fiap.mekano.execution.infrastructure.repository;

import com.fiap.mekano.execution.infrastructure.entity.ProcessedEventEntity;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Repositório Panache de {@code processed_events}.
 */
@ApplicationScoped
public class ProcessedEventPanacheRepository implements PanacheRepository<ProcessedEventEntity> {
}
