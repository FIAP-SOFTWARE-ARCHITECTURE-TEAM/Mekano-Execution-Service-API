package com.fiap.mekano.execution.domain.port.in.command;

import java.util.UUID;

/**
 * Comando de alteração de prioridade de um item da fila.
 *
 * @param osUuid      identificador da OS
 * @param prioridade  nova prioridade (0–9)
 * @param observacao  observação opcional
 */
public record AlterarPrioridadeCommand(UUID osUuid, int prioridade, String observacao) {
}
