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
     * Partição da fila (RN-013) correspondente ao status, quando o status pode ocupar a fila.
     *
     * <p>Mapeamento do DATA_MODEL §2.5.1: {@code AGUARDANDO_DIAGNOSTICO} é Recebida;
     * {@code AGUARDANDO_REPARO} é Aguardando execução; {@code EM_REPARO} e {@code PAUSADA} são Em
     * execução. Finalização solicitada, falha de finalização, finalizada e cancelada ficam fora
     * da fila (CR-007).</p>
     *
     * @return partição da fila ou {@code null} quando o status nunca ocupa a fila
     */
    public FilaStatus filaStatus() {
        return switch (this) {
            case AGUARDANDO_DIAGNOSTICO -> FilaStatus.RECEBIDA;
            case EM_DIAGNOSTICO -> FilaStatus.EM_DIAGNOSTICO;
            case AGUARDANDO_APROVACAO -> FilaStatus.AGUARDANDO_APROVACAO;
            case AGUARDANDO_REPARO -> FilaStatus.AGUARDANDO_EXECUCAO;
            case EM_REPARO, PAUSADA -> FilaStatus.EM_EXECUCAO;
            case FINALIZACAO_SOLICITADA, FINALIZADA, FALHA_FINALIZACAO, CANCELADA -> null;
        };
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
