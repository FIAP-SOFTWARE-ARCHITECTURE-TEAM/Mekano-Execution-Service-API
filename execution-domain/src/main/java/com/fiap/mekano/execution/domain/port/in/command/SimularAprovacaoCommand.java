package com.fiap.mekano.execution.domain.port.in.command;

import java.util.UUID;

/**
 * Comando de simulação de aprovação do orçamento (dev/test).
 *
 * @param osUuid     identificador da OS
 * @param observacao observação opcional
 */
public record SimularAprovacaoCommand(UUID osUuid, String observacao) {
}
