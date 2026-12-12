package com.fiap.mekano.execution.domain.port.in.query;

import com.fiap.mekano.execution.domain.model.Execucao;

/**
 * Item da fila com posição calculada na leitura.
 *
 * @param execucao            execução correspondente
 * @param posicao             posição 1-based dentro da fila da fase
 * @param tempoEsperaMinutos  minutos desde {@code entrouEm}
 */
public record ItemFila(Execucao execucao, long posicao, long tempoEsperaMinutos) {
}
