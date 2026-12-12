package com.fiap.mekano.execution.domain.port.out;

import java.util.UUID;

/**
 * Porta de idempotência dos eventos consumidos.
 */
public interface ProcessedEventPort {

    /**
     * Verifica se o evento já foi processado.
     *
     * @param eventoId identificador do evento
     * @return {@code true} quando já processado
     */
    boolean jaProcessado(UUID eventoId);

    /**
     * Marca o evento como processado na transação atual.
     *
     * @param eventoId   identificador do evento
     * @param tipoEvento tipo do evento
     */
    void registrar(UUID eventoId, String tipoEvento);
}
