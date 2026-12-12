package com.fiap.mekano.execution.domain.port.in.query;

import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.StatusExecucao;

import java.util.UUID;

/**
 * Filtros de consulta de execuções.
 *
 * @param status        filtro por status (opcional)
 * @param fase          filtro por fase (opcional)
 * @param mecanicoUuid  filtro por mecânico (opcional)
 * @param page          página (0-based)
 * @param size          tamanho da página
 */
public record FiltroExecucao(StatusExecucao status,
                             FaseExecucao fase,
                             UUID mecanicoUuid,
                             int page,
                             int size) {
}
