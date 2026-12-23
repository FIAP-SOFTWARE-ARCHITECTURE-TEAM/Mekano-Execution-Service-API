package com.fiap.mekano.execution.domain.port.out;

import com.fiap.mekano.execution.domain.model.ExecucaoEvento;
import com.fiap.mekano.execution.domain.model.Pagina;

import java.util.UUID;

/**
 * Porta de leitura do histórico imutável da execução (DynamoDB {@code execucao_eventos}).
 *
 * <p>O histórico é append-only e gravado pela {@link PersistenciaTransacionalPort}.</p>
 */
public interface ExecucaoEventoRepositoryPort {

    /**
     * Lista o histórico da OS, do mais antigo para o mais recente.
     *
     * @param osUuid identificador da OS
     * @param page   página (base 0)
     * @param size   tamanho da página
     * @return página do histórico
     */
    Pagina<ExecucaoEvento> listarPorOsUuid(UUID osUuid, int page, int size);
}
