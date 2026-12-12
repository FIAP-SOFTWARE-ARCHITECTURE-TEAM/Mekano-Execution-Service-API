package com.fiap.mekano.execution.domain.model;

/**
 * Tipos de evento registrados no histórico imutável da execução.
 */
public enum TipoEventoExecucao {

    /** Execução admitida na fila. */
    EXECUCAO_ADMITIDA,

    /** Diagnóstico iniciado. */
    DIAGNOSTICO_INICIADO,

    /** Diagnóstico concluído. */
    DIAGNOSTICO_FINALIZADO,

    /** Execução pausada. */
    EXECUCAO_PAUSADA,

    /** Execução retomada. */
    EXECUCAO_RETOMADA,

    /** Reparo iniciado. */
    REPARO_INICIADO,

    /** Finalização solicitada ao OS. */
    FINALIZACAO_SOLICITADA,

    /** Finalização não confirmada pelo OS. */
    FINALIZACAO_FALHOU,

    /** Finalização confirmada pelo OS. */
    FINALIZACAO_CONFIRMADA,

    /** Execução cancelada. */
    EXECUCAO_CANCELADA,

    /** Prioridade alterada. */
    PRIORIDADE_ALTERADA,

    /** Mecânico atribuído. */
    MECANICO_ATRIBUIDO,

    /** Estado reconciliado a partir do OS. */
    ESTADO_RECONCILIADO
}
