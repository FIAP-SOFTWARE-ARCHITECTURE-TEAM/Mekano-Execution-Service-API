package com.fiap.mekano.execution.domain.port.out;

/**
 * Porta de gravação atômica do Execution (DynamoDB {@code TransactWriteItems}, RN-051).
 */
public interface PersistenciaTransacionalPort {

    /**
     * Grava a mudança de forma atômica: execução com bloqueio otimista por {@code VERSION},
     * histórico append-only, outbox e marca de idempotência.
     *
     * <p>Em caso de sucesso a versão da execução é atualizada
     * ({@code Execucao#atualizarVersaoPersistida}).</p>
     *
     * @param mudanca mudança a gravar
     * @throws com.fiap.mekano.execution.domain.exception.AppException {@code 409} quando a versão
     *         mudou (concorrência) ou a execução já existe, e {@code 409} de duplicidade quando o
     *         evento de entrada já foi processado
     */
    void gravar(MudancaExecucao mudanca);
}
