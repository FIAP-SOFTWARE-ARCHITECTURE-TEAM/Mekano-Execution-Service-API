package com.fiap.mekano.execution.domain.port.out;

import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.Pagina;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.port.in.query.FiltroExecucao;
import com.fiap.mekano.execution.domain.port.in.query.FiltroFila;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Porta de leitura do aggregate {@link Execucao} (tabela DynamoDB {@code execucoes}).
 *
 * <p>A escrita é feita pela {@link PersistenciaTransacionalPort}.</p>
 */
public interface ExecucaoRepositoryPort {

    /**
     * Busca a execução pelo identificador da OS (chave de partição).
     *
     * @param osUuid identificador da OS
     * @return execução, se existir
     */
    Optional<Execucao> buscarPorOsUuid(UUID osUuid);

    /**
     * Lista execuções com filtros e paginação.
     *
     * @param filtro filtros aplicados
     * @return página de execuções
     */
    Pagina<Execucao> listar(FiltroExecucao filtro);

    /**
     * Lê a fila na ordem da RN-013: as 5 partições do {@code gsi_fila} na ordem Em execução,
     * Aguardando execução, Aguardando aprovação, Em diagnóstico e Recebida, cada uma por
     * {@code FILA_ORDEM}, aplicando os filtros (a paginação é do serviço).
     *
     * @param filtro filtros (fase, status, mecânico e prioridade)
     * @return itens da fila, completos e ordenados
     */
    List<Execucao> listarFila(FiltroFila filtro);

    /**
     * Lista execuções nos status informados, da mais antiga para a mais recente.
     *
     * @param statuses status desejados
     * @param limite   quantidade máxima de execuções
     * @return execuções encontradas
     */
    List<Execucao> listarPorStatuses(List<StatusExecucao> statuses, int limite);
}
