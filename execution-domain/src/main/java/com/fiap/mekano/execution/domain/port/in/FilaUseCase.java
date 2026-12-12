package com.fiap.mekano.execution.domain.port.in;

import com.fiap.mekano.execution.domain.model.Pagina;
import com.fiap.mekano.execution.domain.port.in.query.FiltroFila;
import com.fiap.mekano.execution.domain.port.in.query.ItemFila;

import java.util.UUID;

/**
 * Casos de uso da fila de execução.
 */
public interface FilaUseCase {

    /**
     * Lista a fila ordenada por prioridade e entrada (FIFO), calculando posição e espera.
     *
     * @param filtro filtros e paginação
     * @return página de itens da fila
     */
    Pagina<ItemFila> listar(FiltroFila filtro);

    /**
     * Consulta um item da fila pela OS.
     *
     * @param osUuid identificador da OS
     * @return item com posição e tempo de espera
     */
    ItemFila consultar(UUID osUuid);
}
