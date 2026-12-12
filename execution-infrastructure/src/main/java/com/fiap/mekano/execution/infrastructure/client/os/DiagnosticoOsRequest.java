package com.fiap.mekano.execution.infrastructure.client.os;

import java.util.List;

/**
 * Corpo de {@code PUT /api/v1/os/{id}/finalizar-diagnostico}.
 *
 * @param descricao descrição do diagnóstico
 * @param itens     peças e serviços sugeridos
 */
public record DiagnosticoOsRequest(String descricao, List<ItemDiagnosticoOsRequest> itens) {
}
