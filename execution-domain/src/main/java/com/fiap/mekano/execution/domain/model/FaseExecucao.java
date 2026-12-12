package com.fiap.mekano.execution.domain.model;

/**
 * Fase macro do ciclo de execução da OS.
 */
public enum FaseExecucao {

    /** Fase de diagnóstico. */
    DIAGNOSTICO,

    /** Fase de reparo. */
    REPARO,

    /** Fase de encerramento (finalização solicitada/confirmada). */
    ENCERRAMENTO
}
