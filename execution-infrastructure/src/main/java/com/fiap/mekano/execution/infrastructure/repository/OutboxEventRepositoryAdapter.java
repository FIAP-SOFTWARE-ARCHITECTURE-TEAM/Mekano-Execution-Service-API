package com.fiap.mekano.execution.infrastructure.repository;

import com.fiap.mekano.execution.domain.model.OutboxEvent;
import com.fiap.mekano.execution.domain.model.StatusOutboxEvent;
import com.fiap.mekano.execution.domain.port.out.OutboxEventPort;
import com.fiap.mekano.execution.infrastructure.entity.OutboxEventEntity;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Adaptador Panache da porta {@link OutboxEventPort}.
 */
@ApplicationScoped
public class OutboxEventRepositoryAdapter implements OutboxEventPort {

    private final OutboxEventPanacheRepository repository;

    /**
     * Cria o adaptador.
     *
     * @param repository repositório Panache do outbox
     */
    @Inject
    public OutboxEventRepositoryAdapter(OutboxEventPanacheRepository repository) {
        this.repository = repository;
    }

    @Override
    public OutboxEvent salvar(OutboxEvent evento) {
        OutboxEventEntity entity = paraEntidade(evento);
        if (entity.getId() == null) {
            repository.persist(entity);
        } else {
            entity = repository.getEntityManager().merge(entity);
        }
        repository.flush();
        return paraDominio(entity);
    }

    @Override
    public List<OutboxEvent> buscarPendentes(int limite) {
        return repository.find("status = ?1 order by createdAt asc, id asc",
                        StatusOutboxEvent.PENDING.name())
                .page(0, Math.max(1, limite))
                .list()
                .stream()
                .map(this::paraDominio)
                .toList();
    }

    @Override
    public Optional<OutboxEvent> buscarPorEventId(UUID eventId) {
        return repository.find("eventId", eventId).firstResultOptional().map(this::paraDominio);
    }

    @Override
    public Optional<OutboxEvent> buscarUltimoPorAggregateETipo(UUID aggregateId, String eventType) {
        return repository.find("aggregateId = ?1 and eventType = ?2 order by createdAt desc, id desc",
                        aggregateId, eventType)
                .firstResultOptional()
                .map(this::paraDominio);
    }

    @Override
    public void marcarPublicado(UUID eventId, LocalDateTime publicadoEm) {
        repository.find("eventId", eventId).firstResultOptional().ifPresent(entity -> {
            entity.setStatus(StatusOutboxEvent.PUBLISHED.name());
            entity.setPublishedAt(publicadoEm);
            entity.setLastError(null);
        });
        repository.flush();
    }

    @Override
    public void registrarFalha(UUID eventId, String erro, int maxTentativas, LocalDateTime agora) {
        repository.find("eventId", eventId).firstResultOptional().ifPresent(entity -> {
            int tentativas = entity.getAttempts() + 1;
            entity.setAttempts(tentativas);
            entity.setLastError(erro);
            entity.setStatus(tentativas >= maxTentativas
                    ? StatusOutboxEvent.FAILED.name()
                    : StatusOutboxEvent.PENDING.name());
            if (tentativas >= maxTentativas) {
                entity.setPublishedAt(null);
            }
        });
        repository.flush();
    }

    @Override
    public void reenfileirar(UUID eventId, LocalDateTime agora) {
        repository.find("eventId", eventId).firstResultOptional().ifPresent(entity -> {
            entity.setStatus(StatusOutboxEvent.PENDING.name());
            entity.setAttempts(0);
            entity.setLastError(null);
            entity.setPublishedAt(null);
        });
        repository.flush();
    }

    private OutboxEventEntity paraEntidade(OutboxEvent evento) {
        OutboxEventEntity entity = new OutboxEventEntity();
        entity.setId(evento.id());
        entity.setEventId(evento.eventId());
        entity.setAggregateId(evento.aggregateId());
        entity.setEventType(evento.eventType());
        entity.setPayload(evento.payload());
        entity.setStatus(evento.status().name());
        entity.setAttempts(evento.attempts());
        entity.setLastError(evento.lastError());
        entity.setCreatedAt(evento.createdAt());
        entity.setPublishedAt(evento.publishedAt());
        return entity;
    }

    private OutboxEvent paraDominio(OutboxEventEntity entity) {
        return new OutboxEvent(entity.getId(), entity.getEventId(), entity.getAggregateId(),
                entity.getEventType(), entity.getPayload(), StatusOutboxEvent.valueOf(entity.getStatus()),
                entity.getAttempts(), entity.getLastError(), entity.getCreatedAt(),
                entity.getPublishedAt());
    }
}
