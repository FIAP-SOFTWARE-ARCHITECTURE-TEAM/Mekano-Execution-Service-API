package com.fiap.mekano.execution.domain.port.in.query;

import com.fiap.mekano.execution.domain.model.Execucao;

import java.util.UUID;

/**
 * Resultado da solicitação de finalização assíncrona.
 *
 * @param execucao execução já em {@code FINALIZACAO_SOLICITADA}
 * @param eventId  identidade do evento gravado no outbox
 * @param mensagem mensagem de aceite
 */
public record ResultadoFinalizacao(Execucao execucao, UUID eventId, String mensagem) {
}
