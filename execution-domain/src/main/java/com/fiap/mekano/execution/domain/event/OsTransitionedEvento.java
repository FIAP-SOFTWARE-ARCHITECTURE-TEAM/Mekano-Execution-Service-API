package com.fiap.mekano.execution.domain.event;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Evento {@code OsTransitioned}: reconcilia o status operacional com o {@code statusNovo}.
 *
 * @param eventId         identificador do evento
 * @param osUuid          identificador da OS
 * @param statusAnterior  status anterior no OS
 * @param statusNovo      status novo no OS
 * @param observacao      observação opcional
 * @param occurredAt      instante do evento no OS
 */
public record OsTransitionedEvento(UUID eventId,
                                   UUID osUuid,
                                   String statusAnterior,
                                   String statusNovo,
                                   String observacao,
                                   LocalDateTime occurredAt) implements EventoOs {

    /** Nome do tipo do evento. */
    public static final String TIPO = "OsTransitioned";

    @Override
    public String tipo() {
        return TIPO;
    }
}
