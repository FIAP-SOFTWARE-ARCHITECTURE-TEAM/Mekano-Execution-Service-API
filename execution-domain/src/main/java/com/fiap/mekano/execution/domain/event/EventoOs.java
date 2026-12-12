package com.fiap.mekano.execution.domain.event;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Contrato comum dos eventos de OS consumidos pelo Execution.
 */
public interface EventoOs {

    /**
     * Identificador único do evento (chave de idempotência).
     *
     * @return UUID do evento
     */
    UUID eventId();

    /**
     * Identificador da OS relacionada.
     *
     * @return UUID da OS
     */
    UUID osUuid();

    /**
     * Tipo do evento (atributo {@code eventType}).
     *
     * @return nome do tipo do evento
     */
    String tipo();

    /**
     * Instante em que o evento ocorreu no OS.
     *
     * @return instante do evento (pode ser nulo)
     */
    LocalDateTime occurredAt();
}
