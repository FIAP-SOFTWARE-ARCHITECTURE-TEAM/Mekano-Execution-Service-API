package com.fiap.mekano.execution.domain.model;

/**
 * Status operacional da execução, mantido pelo Execution Service.
 *
 * <p>O {@code StatusOS} continua sendo responsabilidade do OS Service. Este enum representa
 * um estado mais fino, usado para controlar fila, diagnóstico e reparo.</p>
 */
public enum StatusExecucao {

    /** Admitida, aguardando início do diagnóstico (na fila). */
    AGUARDANDO_DIAGNOSTICO,

    /** Diagnóstico em andamento. */
    EM_DIAGNOSTICO,

    /** Pausa local (diagnóstico ou reparo). */
    PAUSADA,

    /** Diagnóstico concluído, aguardando aprovação de orçamento. */
    AGUARDANDO_APROVACAO,

    /** Aprovada, aguardando início do reparo (na fila). */
    AGUARDANDO_REPARO,

    /** Reparo em andamento. */
    EM_REPARO,

    /** Evento de finalização publicado, aguardando confirmação do OS. */
    FINALIZACAO_SOLICITADA,

    /** Confirmada pelo OS. Estado terminal. */
    FINALIZADA,

    /** O OS não confirmou a finalização dentro do timeout. Estado operável. */
    FALHA_FINALIZACAO,

    /** OS cancelada. Estado terminal. */
    CANCELADA;

    /**
     * Indica se o status encerra o ciclo de vida da execução.
     *
     * @return {@code true} para {@link #FINALIZADA} e {@link #CANCELADA}
     */
    public boolean ehTerminal() {
        return this == FINALIZADA || this == CANCELADA;
    }

    /**
     * Indica se a execução está aguardando ação e, portanto, ocupa a fila.
     *
     * @return {@code true} para {@link #AGUARDANDO_DIAGNOSTICO} e {@link #AGUARDANDO_REPARO}
     */
    public boolean estaNaFila() {
        return this == AGUARDANDO_DIAGNOSTICO || this == AGUARDANDO_REPARO;
    }

    /**
     * Fase padrão associada ao status.
     *
     * @return fase correspondente; {@code null} quando o status preserva a fase atual
     */
    public FaseExecucao fasePadrao() {
        return switch (this) {
            case AGUARDANDO_DIAGNOSTICO, EM_DIAGNOSTICO, AGUARDANDO_APROVACAO -> FaseExecucao.DIAGNOSTICO;
            case AGUARDANDO_REPARO, EM_REPARO -> FaseExecucao.REPARO;
            case FINALIZACAO_SOLICITADA, FINALIZADA, FALHA_FINALIZACAO -> FaseExecucao.ENCERRAMENTO;
            case PAUSADA, CANCELADA -> null;
        };
    }
}
