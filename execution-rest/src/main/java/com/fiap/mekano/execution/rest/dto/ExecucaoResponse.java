package com.fiap.mekano.execution.rest.dto;

import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.StatusExecucao;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Detalhe completo de uma execução.
 */
public record ExecucaoResponse(UUID execucaoUuid,
                               UUID osUuid,
                               UUID clienteUuid,
                               UUID veiculoUuid,
                               String descricaoProblema,
                               StatusExecucao status,
                               FaseExecucao fase,
                               int prioridade,
                               UUID mecanicoUuid,
                               String ultimaObservacao,
                               LocalDateTime entrouEm,
                               LocalDateTime diagnosticoIniciadoEm,
                               LocalDateTime diagnosticoFinalizadoEm,
                               LocalDateTime reparoIniciadoEm,
                               LocalDateTime finalizacaoSolicitadaEm,
                               LocalDateTime finalizadaEm,
                               LocalDateTime canceladaEm,
                               LocalDateTime atualizadoEm) {
}
