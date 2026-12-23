package com.fiap.mekano.execution.domain.model;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Evento de saída gravado na tabela DynamoDB {@code outbox_events}.
 *
 * <p>O registro é criado na mesma transação da mudança de estado e publicado de forma
 * assíncrona pelo relay. O {@code eventId} é a chave de idempotência e também o
 * {@code MessageDeduplicationId} no SQS FIFO.</p>
 *
 * @param eventId     identidade do evento
 * @param aggregateId agregado de origem (o {@code osUuid})
 * @param eventType   tipo do evento (ex.: {@code ExecucaoFinalizada})
 * @param payload     corpo JSON enviado ao broker
 * @param status      situação no outbox
 * @param attempts    tentativas de publicação já realizadas
 * @param lastError   último erro de publicação
 * @param createdAt   instante de criação
 * @param publishedAt instante da publicação
 * @param traceParent contexto W3C de quem gravou o evento (RN-056)
 * @param correlationId identificador de correlação de quem gravou o evento (RN-056)
 */
public record OutboxEvent(UUID eventId,
                          UUID aggregateId,
                          String eventType,
                          String payload,
                          StatusOutboxEvent status,
                          int attempts,
                          String lastError,
                          LocalDateTime createdAt,
                          LocalDateTime publishedAt,
                          String traceParent,
                          String correlationId) {

    /** Evento sem contexto de rastreamento; ele é capturado na gravação (RN-056). */
    public OutboxEvent(UUID eventId, UUID aggregateId, String eventType, String payload,
                       StatusOutboxEvent status, int attempts, String lastError, LocalDateTime createdAt,
                       LocalDateTime publishedAt) {
        this(eventId, aggregateId, eventType, payload, status, attempts, lastError, createdAt, publishedAt,
                null, null);
    }

    /**
     * Cria um evento pendente de publicação.
     *
     * @param eventId     identidade do evento
     * @param aggregateId agregado de origem (o {@code osUuid})
     * @param eventType   tipo do evento
     * @param payload     corpo JSON
     * @param createdAt   instante de criação
     * @return evento em {@link StatusOutboxEvent#PENDING}
     */
    public static OutboxEvent pendente(UUID eventId,
                                       UUID aggregateId,
                                       String eventType,
                                       String payload,
                                       LocalDateTime createdAt) {
        return new OutboxEvent(eventId, aggregateId, eventType, payload,
                StatusOutboxEvent.PENDING, 0, null, createdAt, null);
    }
}
