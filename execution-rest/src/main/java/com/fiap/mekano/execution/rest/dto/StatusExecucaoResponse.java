package com.fiap.mekano.execution.rest.dto;

import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.StatusExecucao;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Resumo público do status operacional (sem dados pessoais).
 */
public record StatusExecucaoResponse(UUID osUuid,
                                     StatusExecucao status,
                                     FaseExecucao fase,
                                     LocalDateTime atualizadoEm) {
}
