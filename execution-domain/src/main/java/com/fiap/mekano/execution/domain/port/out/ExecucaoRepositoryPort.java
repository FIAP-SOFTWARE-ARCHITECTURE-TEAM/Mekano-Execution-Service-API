package com.fiap.mekano.execution.domain.port.out;

import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.Pagina;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.port.in.query.FiltroExecucao;
import com.fiap.mekano.execution.domain.port.in.query.FiltroFila;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Porta de persistência do aggregate {@link Execucao}.
 */
public interface ExecucaoRepositoryPort {

    /**
     * Persiste (insert ou update) a execução.
     *
     * @param execucao execução a salvar
     * @return execução persistida com chave primária
     */
    Execucao salvar(Execucao execucao);

    /**
     * Busca a execução pelo identificador da OS.
     *
     * @param osUuid identificador da OS
     * @return execução, se existir
     */
    Optional<Execucao> buscarPorOsUuid(UUID osUuid);

    /**
     * Busca a execução pelo UUID público.
     *
     * @param uuid UUID da execução
     * @return execução, se existir
     */
    Optional<Execucao> buscarPorUuid(UUID uuid);

    /**
     * Verifica se existe execução para a OS.
     *
     * @param osUuid identificador da OS
     * @return {@code true} quando existe
     */
    boolean existePorOsUuid(UUID osUuid);

    /**
     * Lista execuções com filtros e paginação.
     *
     * @param filtro filtros aplicados
     * @return página de execuções
     */
    Pagina<Execucao> listar(FiltroExecucao filtro);

    /**
     * Lista os itens da fila ordenados por prioridade, entrada e id.
     *
     * @param filtro filtros e paginação
     * @return itens da página
     */
    List<Execucao> listarFila(FiltroFila filtro);

    /**
     * Conta os itens da fila para o filtro informado.
     *
     * @param filtro filtros aplicados
     * @return total de itens
     */
    long contarFila(FiltroFila filtro);

    /**
     * Conta quantos itens da fila estão à frente do item informado.
     *
     * @param fase       fase do item
     * @param prioridade prioridade do item
     * @param entrouEm   instante de entrada do item
     * @param id         chave primária do item
     * @return quantidade de itens à frente
     */
    long contarAntesNaFila(FaseExecucao fase, int prioridade, LocalDateTime entrouEm, Long id);

    /**
     * Lista execuções nos status informados, da mais antiga para a mais recente.
     *
     * @param statuses status desejados
     * @param limite   quantidade máxima de execuções
     * @return execuções encontradas
     */
    List<Execucao> listarPorStatuses(List<StatusExecucao> statuses, int limite);
}
