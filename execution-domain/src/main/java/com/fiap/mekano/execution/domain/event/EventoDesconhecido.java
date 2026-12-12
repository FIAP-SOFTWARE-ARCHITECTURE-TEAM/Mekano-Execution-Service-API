package com.fiap.mekano.execution.domain.event;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Evento recebido que o Execution não consome.
 *
 * <p>É registrado como processado para não voltar à fila, conforme a estratégia de idempotência.</p>
 *
 * @param eventId    identificador do evento (pode ser nulo se ausente no payload)
 * @param osUuid     identificador da OS (pode ser nulo)
 * @param tipo       tipo recebido
 * @param occurredAt instante do evento
 */
public record EventoDesconhecido(UUID eventId,
                                 UUID osUuid,
                                 String tipo,
                                 LocalDateTime occurredAt) implements EventoOs {

    /** Nome do tipo usado quando o evento não é reconhecido. */
    public static final String TIPO = "DESCONHECIDO";

    @Override
    public String tipo() {
        return tipo == null || tipo.isBlank() ? TIPO : tipo;
    }
}
