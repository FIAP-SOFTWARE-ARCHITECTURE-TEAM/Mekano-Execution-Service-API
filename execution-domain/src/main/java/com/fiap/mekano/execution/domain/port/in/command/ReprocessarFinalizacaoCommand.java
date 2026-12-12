package com.fiap.mekano.execution.domain.port.in.command;

import java.util.UUID;

/**
 * Comando de reprocessamento de uma finalização que falhou.
 *
 * @param osUuid     identificador da OS
 * @param observacao observação opcional
 */
public record ReprocessarFinalizacaoCommand(UUID osUuid, String observacao) {
}
