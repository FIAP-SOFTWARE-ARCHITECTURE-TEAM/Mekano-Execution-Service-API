package com.fiap.mekano.execution.domain.event;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Evento {@code OSCancelada}: cancela a execução localmente.
 *
 * @param eventId    identificador do evento
 * @param osUuid     identificador da OS
 * @param motivo     motivo do cancelamento
 * @param occurredAt instante do evento no OS
 */
public record OsCanceladaEvento(UUID eventId,
                                UUID osUuid,
                                String motivo,
                                LocalDateTime occurredAt) implements EventoOs {

    /** Nome do tipo do evento. */
    public static final String TIPO = "OSCancelada";

    @Override
    public String tipo() {
        return TIPO;
    }
}
