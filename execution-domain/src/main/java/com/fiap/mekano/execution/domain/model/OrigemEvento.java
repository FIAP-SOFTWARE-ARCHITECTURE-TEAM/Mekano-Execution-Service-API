package com.fiap.mekano.execution.domain.model;

/**
 * Origem que motivou uma transição registrada no histórico da execução.
 */
public enum OrigemEvento {

    /** Evento consumido do OS Service. */
    EVENTO_OS,

    /** Comando recebido pela API REST do Execution. */
    COMANDO_API,

    /** Reconciliação periódica com o OS. */
    RECONCILIACAO,

    /** Ação interna do próprio serviço (jobs, timeouts). */
    SISTEMA
}
