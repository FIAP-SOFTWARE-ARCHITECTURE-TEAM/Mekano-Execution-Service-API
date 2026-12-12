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
}
