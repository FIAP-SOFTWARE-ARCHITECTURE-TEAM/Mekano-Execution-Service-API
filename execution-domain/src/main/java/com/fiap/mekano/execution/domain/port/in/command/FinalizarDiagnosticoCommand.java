package com.fiap.mekano.execution.domain.port.in.command;

import com.fiap.mekano.execution.domain.valueobject.ItemDiagnostico;

import java.util.List;
import java.util.UUID;

/**
 * Comando de finalização do diagnóstico.
 *
 * @param osUuid      identificador da OS
 * @param descricao   descrição do diagnóstico
 * @param itens       peças e serviços sugeridos
 * @param observacao  observação opcional
 */
public record FinalizarDiagnosticoCommand(UUID osUuid,
                                          String descricao,
                                          List<ItemDiagnostico> itens,
                                          String observacao) {
}
