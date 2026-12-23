package com.fiap.mekano.execution.domain.port.out;

import java.util.UUID;

/**
 * Porta de consulta da idempotência de entrada ({@code processed_events}).
 *
 * <p>A marca é gravada na mesma transação da mudança de estado, via
 * {@link MudancaExecucao#processado()}.</p>
 */
public interface ProcessedEventPort {

    /**
     * Indica se o evento já foi aplicado.
     *
     * @param eventoId identidade do evento
     * @return {@code true} quando já foi processado
     */
    boolean jaProcessado(UUID eventoId);
}
