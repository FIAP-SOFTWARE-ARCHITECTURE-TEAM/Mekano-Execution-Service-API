package com.fiap.mekano.execution.domain.port.in.command;

import java.util.UUID;

/**
 * Comando de início do reparo de uma OS.
 *
 * @param osUuid       identificador da OS
 * @param mecanicoUuid mecânico responsável (obrigatório)
 * @param observacao   observação opcional
 */
public record IniciarReparoCommand(UUID osUuid, UUID mecanicoUuid, String observacao) {
}
