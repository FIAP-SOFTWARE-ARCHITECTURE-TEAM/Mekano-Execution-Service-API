package com.fiap.mekano.execution.domain.port.in.command;

import java.util.UUID;

/**
 * Comando de solicitação de finalização do reparo.
 *
 * @param osUuid     identificador da OS
 * @param observacao observação final opcional
 */
public record FinalizarExecucaoCommand(UUID osUuid, String observacao) {
}
