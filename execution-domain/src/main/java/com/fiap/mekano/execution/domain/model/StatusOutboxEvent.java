package com.fiap.mekano.execution.domain.model;

/**
 * Situação de um evento na tabela {@code outbox_events}.
 */
public enum StatusOutboxEvent {

    /** Aguardando publicação no broker. */
    PENDING,

    /** Publicado com sucesso no broker. */
    PUBLISHED,

    /** Esgotou as tentativas de publicação; exige intervenção. */
    FAILED
}
