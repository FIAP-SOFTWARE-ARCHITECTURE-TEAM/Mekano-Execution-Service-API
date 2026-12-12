package com.fiap.mekano.execution.infrastructure.client.os;

import java.util.UUID;

/**
 * Corpo de {@code PUT /api/v1/os/{id}/iniciar-execucao}.
 *
 * @param mecanicoUuid mecânico responsável
 * @param observacao   observação opcional
 */
public record IniciarExecucaoOsRequest(UUID mecanicoUuid, String observacao) {
}
