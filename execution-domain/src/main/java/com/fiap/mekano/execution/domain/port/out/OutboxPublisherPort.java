package com.fiap.mekano.execution.domain.port.out;

import com.fiap.mekano.execution.domain.model.OutboxEvent;

/**
 * Porta de publicação de eventos do outbox no broker.
 */
public interface OutboxPublisherPort {

    /**
     * Publica um evento no broker configurado.
     *
     * @param evento evento a publicar
     */
    void publicar(OutboxEvent evento);
}
