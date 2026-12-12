package com.fiap.mekano.execution.domain.port.in;

import com.fiap.mekano.execution.domain.event.EventoOs;

/**
 * Caso de uso de processamento de eventos inbound do OS.
 */
public interface ProcessarEventoOsUseCase {

    /**
     * Processa um evento de forma idempotente por {@code eventId}.
     *
     * @param evento evento recebido
     * @return resultado do processamento
     */
    ResultadoProcessamento processar(EventoOs evento);
}
