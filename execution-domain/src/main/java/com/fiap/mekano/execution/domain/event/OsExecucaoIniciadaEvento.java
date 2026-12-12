package com.fiap.mekano.execution.domain.event;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Evento {@code OSExecucaoIniciada}: confirma {@code EM_REPARO} e registra o mecânico.
 *
 * @param eventId       identificador do evento
 * @param osUuid        identificador da OS
 * @param mecanicoUuid  mecânico que iniciou a execução
 * @param observacao    observação opcional
 * @param occurredAt    instante do evento no OS
 */
public record OsExecucaoIniciadaEvento(UUID eventId,
                                       UUID osUuid,
                                       UUID mecanicoUuid,
                                       String observacao,
                                       LocalDateTime occurredAt) implements EventoOs {

    /** Nome do tipo do evento. */
    public static final String TIPO = "OSExecucaoIniciada";

    @Override
    public String tipo() {
        return TIPO;
    }
}
