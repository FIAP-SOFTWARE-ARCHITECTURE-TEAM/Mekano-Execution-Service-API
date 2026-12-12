package com.fiap.mekano.execution.domain.port.in.command;

import java.util.UUID;

/**
 * Comando de admissão de uma OS na fila de execução.
 *
 * @param osUuid            identificador da OS
 * @param clienteUuid       identificador do cliente
 * @param veiculoUuid       identificador do veículo
 * @param descricaoProblema descrição do problema relatado
 * @param prioridade        prioridade (nula aplica o padrão 5)
 * @param observacao        observação opcional
 */
public record AdmitirExecucaoCommand(UUID osUuid,
                                     UUID clienteUuid,
                                     UUID veiculoUuid,
                                     String descricaoProblema,
                                     Integer prioridade,
                                     String observacao) {
}
