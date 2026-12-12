package com.fiap.mekano.execution.domain.port.in.command;

import java.util.UUID;

/**
 * Comando de atribuição de mecânico a um item da fila.
 *
 * @param osUuid        identificador da OS
 * @param mecanicoUuid  identificador opaco do mecânico
 * @param observacao    observação opcional
 */
public record AtribuirMecanicoCommand(UUID osUuid, UUID mecanicoUuid, String observacao) {
}
