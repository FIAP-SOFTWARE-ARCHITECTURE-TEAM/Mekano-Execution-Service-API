package com.fiap.mekano.execution.domain.event;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Evento {@code OSFinalizada}: confirma a finalização da execução.
 *
 * @param eventId       identificador do evento
 * @param osUuid        identificador da OS
 * @param clienteUuid   identificador do cliente
 * @param orcamentoUuid identificador do orçamento
 * @param valorTotal    valor total da OS
 * @param occurredAt    instante do evento no OS
 */
public record OsFinalizadaEvento(UUID eventId,
                                 UUID osUuid,
                                 UUID clienteUuid,
                                 UUID orcamentoUuid,
                                 BigDecimal valorTotal,
                                 LocalDateTime occurredAt) implements EventoOs {

    /** Nome do tipo do evento. */
    public static final String TIPO = "OSFinalizada";

    @Override
    public String tipo() {
        return TIPO;
    }
}
