package com.fiap.mekano.execution.rest.dto;

import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.StatusExecucao;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Item da fila retornado pela API.
 */
public record FilaItemResponse(UUID osUuid,
                               UUID execucaoUuid,
                               UUID clienteUuid,
                               UUID veiculoUuid,
                               String descricaoProblema,
                               FaseExecucao fase,
                               StatusExecucao status,
                               int prioridade,
                               long posicao,
                               long tempoEsperaMinutos,
                               UUID mecanicoUuid,
                               LocalDateTime entrouEm) {
}
