package com.fiap.mekano.execution.domain.port.in.command;

import java.util.UUID;

/**
 * Comando de retomada de uma execução pausada.
 *
 * @param osUuid     identificador da OS
 * @param observacao observação opcional
 */
public record RetomarExecucaoCommand(UUID osUuid, String observacao) {
}
