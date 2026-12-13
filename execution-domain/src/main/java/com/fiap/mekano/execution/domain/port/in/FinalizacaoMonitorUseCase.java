package com.fiap.mekano.execution.domain.port.in;

/**
 * Caso de uso de acompanhamento da finalização assíncrona.
 */
public interface FinalizacaoMonitorUseCase {

    /**
     * Verifica as finalizações pendentes no OS: confirma as já finalizadas e marca falha
     * quando o timeout é excedido.
     *
     * @return quantidade de execuções alteradas
     */
    int verificarPendentes();

    /**
     * Reconcilia execuções em falha ou com finalização pendente que já foram finalizadas no OS.
     *
     * @return quantidade de execuções alteradas
     */
    int reconciliar();
}
