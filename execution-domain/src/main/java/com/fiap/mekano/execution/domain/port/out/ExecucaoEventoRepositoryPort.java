package com.fiap.mekano.execution.domain.port.out;

import com.fiap.mekano.execution.domain.model.ExecucaoEvento;
import com.fiap.mekano.execution.domain.model.Pagina;

import java.util.UUID;

/**
 * Porta de persistência do histórico append-only de execução.
 */
public interface ExecucaoEventoRepositoryPort {

    /**
     * Persiste um evento de histórico.
     *
     * @param evento evento a salvar
     * @return evento persistido
     */
    ExecucaoEvento salvar(ExecucaoEvento evento);

    /**
     * Lista o histórico de uma OS, do mais recente para o mais antigo.
     *
     * @param osUuid identificador da OS
     * @param page   página (0-based)
     * @param size   tamanho da página
     * @return página de eventos
     */
    Pagina<ExecucaoEvento> listarPorOsUuid(UUID osUuid, int page, int size);
}
