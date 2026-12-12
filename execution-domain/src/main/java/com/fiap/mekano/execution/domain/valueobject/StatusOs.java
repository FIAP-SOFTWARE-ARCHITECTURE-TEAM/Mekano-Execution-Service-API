package com.fiap.mekano.execution.domain.valueobject;

import java.util.UUID;

/**
 * Status atual da OS, conforme o OS Service (fonte da verdade do {@code StatusOS}).
 *
 * @param osUuid identificador da OS consultada
 * @param status nome do status no OS (ex.: {@code EM_DIAGNOSTICO})
 */
public record StatusOs(UUID osUuid, String status) {

    /**
     * Indica se o OS já está no status informado.
     *
     * @param esperado status esperado (comparação sem diferenciar maiúsculas)
     * @return {@code true} quando o status atual coincide
     */
    public boolean estaEm(String esperado) {
        return status != null && esperado != null && status.equalsIgnoreCase(esperado);
    }
}
