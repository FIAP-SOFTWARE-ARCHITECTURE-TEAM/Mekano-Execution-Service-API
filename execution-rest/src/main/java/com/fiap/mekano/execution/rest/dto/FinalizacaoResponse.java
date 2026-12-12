package com.fiap.mekano.execution.rest.dto;

import com.fiap.mekano.execution.domain.model.StatusExecucao;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Resposta assíncrona dos comandos de finalização.
 *
 * @param osUuid                    identificador da OS
 * @param execucaoUuid              identificador da execução
 * @param status                    status operacional após a solicitação
 * @param eventId                   identidade do evento gravado no outbox
 * @param mensagem                  mensagem de aceite
 * @param finalizacaoSolicitadaEm   instante da solicitação
 */
public record FinalizacaoResponse(UUID osUuid,
                                  UUID execucaoUuid,
                                  StatusExecucao status,
                                  UUID eventId,
                                  String mensagem,
                                  LocalDateTime finalizacaoSolicitadaEm) {
}
