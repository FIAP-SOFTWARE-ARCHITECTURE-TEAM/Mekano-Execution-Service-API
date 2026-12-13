package com.fiap.mekano.execution.domain.port.out;

import com.fiap.mekano.execution.domain.valueobject.ItemDiagnostico;
import com.fiap.mekano.execution.domain.valueobject.StatusOs;

import java.util.List;
import java.util.UUID;

/**
 * Porta de integração com o OS Service.
 *
 * <p>O OS é o dono do {@code StatusOS}; o Execution solicita as transições e consulta o status
 * para reconciliar respostas {@code 422} (idempotência).</p>
 */
public interface OsClientPort {

    /**
     * Consulta o status atual da OS.
     *
     * @param osUuid identificador da OS
     * @return status retornado pelo OS
     */
    StatusOs consultarStatus(UUID osUuid);

    /**
     * Solicita ao OS o início do diagnóstico ({@code RECEBIDA → EM_DIAGNOSTICO}).
     *
     * @param osUuid identificador da OS
     */
    void iniciarDiagnostico(UUID osUuid);

    /**
     * Solicita ao OS a finalização do diagnóstico ({@code EM_DIAGNOSTICO → AGUARDANDO_APROVACAO}).
     *
     * @param osUuid        identificador da OS
     * @param descricao     descrição do diagnóstico
     * @param itens         peças e serviços sugeridos
     */
    void finalizarDiagnostico(UUID osUuid, String descricao, List<ItemDiagnostico> itens);

    /**
     * Solicita ao OS o início da execução ({@code AGUARDANDO_EXECUCAO → EM_EXECUCAO}).
     *
     * @param osUuid       identificador da OS
     * @param mecanicoUuid mecânico responsável
     * @param observacao   observação opcional
     */
    void iniciarExecucao(UUID osUuid, UUID mecanicoUuid, String observacao);
}
