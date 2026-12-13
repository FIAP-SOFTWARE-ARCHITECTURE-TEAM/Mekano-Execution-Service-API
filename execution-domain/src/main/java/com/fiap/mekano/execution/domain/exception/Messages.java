package com.fiap.mekano.execution.domain.exception;

import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;

import java.util.UUID;

/**
 * Mensagens de domínio em PT-BR.
 */
public final class Messages {

    private Messages() {
    }

    /**
     * Execução não encontrada para a OS.
     *
     * @param osUuid identificador da OS
     * @return mensagem formatada
     */
    public static String execucaoNaoEncontrada(UUID osUuid) {
        return "Execução não encontrada para a OS %s".formatted(osUuid);
    }

    /**
     * Item de fila não encontrado.
     *
     * @param osUuid identificador da OS
     * @return mensagem formatada
     */
    public static String itemFilaNaoEncontrado(UUID osUuid) {
        return "A OS %s não está aguardando na fila de execução".formatted(osUuid);
    }

    /**
     * OS já admitida com dados divergentes.
     *
     * @param osUuid identificador da OS
     * @return mensagem formatada
     */
    public static String osJaAdmitidaDivergente(UUID osUuid) {
        return "A OS %s já foi admitida com dados divergentes dos informados".formatted(osUuid);
    }

    /**
     * Prioridade fora da faixa permitida.
     *
     * @param valor valor informado
     * @return mensagem formatada
     */
    public static String prioridadeForaDaFaixa(int valor) {
        return "Prioridade %d fora da faixa permitida (%d a %d)"
                .formatted(valor, PrioridadeExecucao.MINIMA, PrioridadeExecucao.MAXIMA);
    }

    /**
     * Transição de estado não permitida.
     *
     * @param atual status atual
     * @param alvo  status desejado
     * @return mensagem formatada
     */
    public static String transicaoInvalida(StatusExecucao atual, StatusExecucao alvo) {
        return "Transição de %s para %s não é permitida".formatted(atual, alvo);
    }

    /**
     * Operação disponível somente para itens na fila.
     *
     * @param status status atual
     * @return mensagem formatada
     */
    public static String somenteItensDaFila(StatusExecucao status) {
        return "A operação exige uma execução na fila; status atual: %s".formatted(status);
    }

    /**
     * Mecânico obrigatório.
     *
     * @return mensagem
     */
    public static String mecanicoObrigatorio() {
        return "O mecânico é obrigatório";
    }

    /**
     * Dados obrigatórios ausentes na admissão.
     *
     * @param campo nome do campo
     * @return mensagem formatada
     */
    public static String campoObrigatorio(String campo) {
        return "O campo %s é obrigatório".formatted(campo);
    }

    /**
     * Evento inválido.
     *
     * @param motivo motivo da invalidação
     * @return mensagem formatada
     */
    public static String eventoInvalido(String motivo) {
        return "Evento inválido: %s".formatted(motivo);
    }

    /**
     * Diagnóstico não pode ser iniciado no status atual.
     *
     * @param status status atual
     * @return mensagem formatada
     */
    public static String diagnosticoNaoIniciavel(StatusExecucao status) {
        return "O diagnóstico só pode ser iniciado em AGUARDANDO_DIAGNOSTICO ou EM_DIAGNOSTICO; status atual: %s"
                .formatted(status);
    }

    /**
     * Diagnóstico não pode ser finalizado no status atual.
     *
     * @param status status atual
     * @return mensagem formatada
     */
    public static String diagnosticoNaoFinalizavel(StatusExecucao status) {
        return "O diagnóstico só pode ser finalizado em EM_DIAGNOSTICO; status atual: %s".formatted(status);
    }

    /**
     * Aprovação simulada somente é permitida em {@code AGUARDANDO_APROVACAO}.
     *
     * @param status status atual
     * @return mensagem formatada
     */
    public static String aprovacaoNaoSimulavel(StatusExecucao status) {
        return "A aprovação só pode ser simulada em AGUARDANDO_APROVACAO; status atual: %s".formatted(status);
    }

    /**
     * Simulação de aprovação desabilitada por configuração.
     *
     * @return mensagem
     */
    public static String simulacaoDesabilitada() {
        return "A simulação de aprovação está desabilitada neste ambiente";
    }

    /**
     * OS indisponível para comunicação síncrona.
     *
     * @param osUuid identificador da OS
     * @return mensagem formatada
     */
    public static String osIndisponivel(UUID osUuid) {
        return "O OS Service está indisponível para a OS %s".formatted(osUuid);
    }

    /**
     * OS não encontrada no OS Service.
     *
     * @param osUuid identificador da OS
     * @return mensagem formatada
     */
    public static String osNaoEncontrada(UUID osUuid) {
        return "A OS %s não foi encontrada no OS Service".formatted(osUuid);
    }

    /**
     * OS recusou a requisição por payload inválido.
     *
     * @param osUuid identificador da OS
     * @return mensagem formatada
     */
    public static String osRecusouRequisicao(UUID osUuid) {
        return "O OS Service recusou a requisição da OS %s".formatted(osUuid);
    }

    /**
     * Integração síncrona com o OS desabilitada por configuração.
     *
     * @return mensagem
     */
    public static String integracaoOsDesabilitada() {
        return "A integração com o OS Service está desabilitada neste ambiente";
    }

    /**
     * Transição recusada pelo OS.
     *
     * @param osUuid      identificador da OS
     * @param statusAtual status atual retornado pelo OS
     * @return mensagem formatada
     */
    public static String transicaoOsInvalida(UUID osUuid, String statusAtual) {
        return "O OS %s recusou a transição; status atual no OS: %s".formatted(osUuid, statusAtual);
    }

    /**
     * Transição recusada pelo OS antes da reconciliação.
     *
     * @param osUuid identificador da OS
     * @return mensagem formatada
     */
    public static String transicaoOsRecusada(UUID osUuid) {
        return "O OS Service recusou a transição da OS %s".formatted(osUuid);
    }

    /**
     * Diagnóstico sem descrição.
     *
     * @return mensagem
     */
    public static String diagnosticoSemDescricao() {
        return "A descrição do diagnóstico é obrigatória";
    }

    /**
     * Reparo não pode ser iniciado no status atual.
     *
     * @param status status atual
     * @return mensagem formatada
     */
    public static String reparoNaoIniciavel(StatusExecucao status) {
        return "O reparo só pode ser iniciado em AGUARDANDO_REPARO ou EM_REPARO; status atual: %s"
                .formatted(status);
    }

    /**
     * Pausa não permitida no status atual.
     *
     * @param status status atual
     * @return mensagem formatada
     */
    public static String pausaNaoPermitida(StatusExecucao status) {
        return "A pausa só é permitida em EM_DIAGNOSTICO ou EM_REPARO; status atual: %s"
                .formatted(status);
    }

    /**
     * Motivo da pausa obrigatório.
     *
     * @return mensagem
     */
    public static String motivoPausaObrigatorio() {
        return "O motivo da pausa é obrigatório";
    }

    /**
     * Retomada não permitida no status atual.
     *
     * @param status status atual
     * @return mensagem formatada
     */
    public static String retomadaNaoPermitida(StatusExecucao status) {
        return "A retomada só é permitida em PAUSADA; status atual: %s".formatted(status);
    }

    /**
     * Finalização não permitida no status atual.
     *
     * @param status status atual
     * @return mensagem formatada
     */
    public static String finalizacaoNaoPermitida(StatusExecucao status) {
        return "A finalização só é permitida em EM_REPARO; status atual: %s".formatted(status);
    }

    /**
     * Reprocessamento não permitido no status atual.
     *
     * @param status status atual
     * @return mensagem formatada
     */
    public static String reprocessamentoNaoPermitido(StatusExecucao status) {
        return "O reprocessamento só é permitido em FALHA_FINALIZACAO; status atual: %s"
                .formatted(status);
    }

    /**
     * Finalização não confirmada pelo OS dentro do timeout.
     *
     * @return mensagem
     */
    public static String finalizacaoNaoConfirmada() {
        return "O OS Service não confirmou a finalização dentro do prazo";
    }

    /**
     * Fila do outbox ainda não configurada.
     *
     * @return mensagem
     */
    public static String filaSaidaNaoConfigurada() {
        return "A fila de saída do OS não está configurada";
    }
}
