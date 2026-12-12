package com.fiap.mekano.execution.infrastructure.repository;

import com.fiap.mekano.execution.domain.port.out.ProcessedEventPort;
import com.fiap.mekano.execution.infrastructure.entity.ProcessedEventEntity;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Adaptador Panache da porta de idempotência.
 */
@ApplicationScoped
public class ProcessedEventAdapter implements ProcessedEventPort {

    private final ProcessedEventPanacheRepository repository;

    /**
     * Cria o adaptador.
     *
     * @param repository repositório Panache
     */
    @Inject
    public ProcessedEventAdapter(ProcessedEventPanacheRepository repository) {
        this.repository = repository;
    }

    @Override
    public boolean jaProcessado(UUID eventoId) {
        return repository.count("eventoId", eventoId) > 0;
    }

    @Override
    public void registrar(UUID eventoId, String tipoEvento) {
        ProcessedEventEntity entity = new ProcessedEventEntity();
        entity.setEventoId(eventoId);
        entity.setTipoEvento(tipoEvento);
        entity.setProcessadoEm(LocalDateTime.now());
        repository.persist(entity);
    }
}
