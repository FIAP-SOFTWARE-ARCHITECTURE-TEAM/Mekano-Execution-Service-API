package com.fiap.mekano.execution.domain.event;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Evento {@code OrdemDeServicoCriada}: admite a OS na fila em {@code AGUARDANDO_DIAGNOSTICO}.
 *
 * @param eventId            identificador do evento
 * @param osUuid             identificador da OS
 * @param clienteUuid        identificador do cliente
 * @param veiculoUuid        identificador do veículo
 * @param descricaoProblema  descrição do problema relatado
 * @param occurredAt         instante do evento no OS
 */
public record OrdemDeServicoCriadaEvento(UUID eventId,
                                         UUID osUuid,
                                         UUID clienteUuid,
                                         UUID veiculoUuid,
                                         String descricaoProblema,
                                         LocalDateTime occurredAt) implements EventoOs {

    /** Nome do tipo do evento. */
    public static final String TIPO = "OrdemDeServicoCriada";

    @Override
    public String tipo() {
        return TIPO;
    }
}
