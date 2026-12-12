package com.fiap.mekano.execution.domain.port.in.query;

import com.fiap.mekano.execution.domain.model.Execucao;

/**
 * Resultado da admissão de uma OS.
 *
 * @param execucao execução admitida (nova ou já existente)
 * @param criada   {@code true} quando a execução acabou de ser criada
 */
public record ResultadoAdmissao(Execucao execucao, boolean criada) {
}
