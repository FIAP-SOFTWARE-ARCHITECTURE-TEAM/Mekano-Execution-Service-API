package com.fiap.mekano.execution.infrastructure.repository;

import com.fiap.mekano.execution.infrastructure.entity.ExecucaoEventoEntity;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Repositório Panache de {@code execucao_eventos}.
 */
@ApplicationScoped
public class ExecucaoEventoPanacheRepository implements PanacheRepository<ExecucaoEventoEntity> {
}
