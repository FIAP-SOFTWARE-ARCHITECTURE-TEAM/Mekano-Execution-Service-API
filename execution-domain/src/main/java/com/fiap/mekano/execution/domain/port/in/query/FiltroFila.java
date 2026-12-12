package com.fiap.mekano.execution.domain.port.in.query;

import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.StatusExecucao;

import java.util.UUID;

/**
 * Filtros de consulta da fila de execução.
 *
 * @param fase          filtro por fase (opcional)
 * @param status        filtro por status (opcional)
 * @param mecanicoUuid  filtro por mecânico (opcional)
 * @param prioridade    filtro por prioridade (opcional)
 * @param page          página (0-based)
 * @param size          tamanho da página
 */
public record FiltroFila(FaseExecucao fase,
                         StatusExecucao status,
                         UUID mecanicoUuid,
                         Integer prioridade,
                         int page,
                         int size) {
}
