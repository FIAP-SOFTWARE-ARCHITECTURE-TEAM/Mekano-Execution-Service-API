package com.fiap.mekano.execution.domain.port.in.command;

import java.util.UUID;

/**
 * Comando de pausa local de uma execução.
 *
 * @param osUuid identificador da OS
 * @param motivo motivo da pausa (obrigatório)
 */
public record PausarExecucaoCommand(UUID osUuid, String motivo) {
}
