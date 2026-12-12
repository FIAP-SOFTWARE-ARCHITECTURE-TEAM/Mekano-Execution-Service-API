package com.fiap.mekano.execution.domain.port.in.command;

import java.util.UUID;

/**
 * Comando de início do diagnóstico de uma OS.
 *
 * @param osUuid       identificador da OS
 * @param mecanicoUuid mecânico responsável (opcional nesta fase)
 * @param observacao   observação opcional
 */
public record IniciarDiagnosticoCommand(UUID osUuid, UUID mecanicoUuid, String observacao) {
}
