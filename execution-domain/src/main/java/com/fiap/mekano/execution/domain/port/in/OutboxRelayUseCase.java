package com.fiap.mekano.execution.domain.port.in;

/**
 * Caso de uso do relay do outbox.
 */
public interface OutboxRelayUseCase {

    /**
     * Publica os eventos pendentes no broker.
     *
     * @return quantidade de eventos publicados
     */
    int publicarPendentes();
}
