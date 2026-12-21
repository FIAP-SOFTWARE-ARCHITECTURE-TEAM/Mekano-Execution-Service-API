package com.fiap.mekano.execution.domain.model;

import java.util.List;

/**
 * Partição da fila de execução (RN-013), na ordem em que a fila é lida.
 *
 * <p>É o valor do atributo {@code FILA_STATUS} do índice esparso {@code gsi_fila}: só existe
 * enquanto a OS está na fila (DATA_MODEL §2.5.1).</p>
 */
public enum FilaStatus {

    /** Em reparo ou pausada. */
    EM_EXECUCAO,

    /** Aprovada, aguardando o início do reparo. */
    AGUARDANDO_EXECUCAO,

    /** Diagnóstico concluído, aguardando a decisão do cliente. */
    AGUARDANDO_APROVACAO,

    /** Diagnóstico em andamento. */
    EM_DIAGNOSTICO,

    /** Recém-admitida, aguardando o diagnóstico. */
    RECEBIDA;

    /**
     * Ordem fixa de leitura da fila (RN-013): Em execução, Aguardando execução, Aguardando
     * aprovação, Em diagnóstico e Recebida.
     *
     * @return partições na ordem da RN-013
     */
    public static List<FilaStatus> ordemDaFila() {
        return List.of(values());
    }
}
