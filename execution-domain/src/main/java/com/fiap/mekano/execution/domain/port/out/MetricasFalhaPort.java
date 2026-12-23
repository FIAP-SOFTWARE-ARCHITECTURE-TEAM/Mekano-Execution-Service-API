package com.fiap.mekano.execution.domain.port.out;

import java.util.UUID;

/**
 * Porta de observabilidade das falhas definitivas de processamento (RN-048).
 */
public interface MetricasFalhaPort {

    /** Origem: mensagem do outbox que passou a {@code FAILED}. */
    String ORIGEM_OUTBOX = "outbox";

    /** Origem: mensagem válida que esgotou as tentativas de consumo e vai à DLQ. */
    String ORIGEM_DLQ = "dlq";

    /**
     * Registra a falha definitiva: incrementa a métrica e grava log de erro com o {@code osUuid}.
     *
     * @param origem     {@link #ORIGEM_OUTBOX} ou {@link #ORIGEM_DLQ}
     * @param osUuid     OS afetada (pode ser nula quando a mensagem não a traz)
     * @param tipoEvento tipo do evento (pode ser nulo)
     * @param motivo     motivo da falha
     */
    void registrarFalhaDefinitiva(String origem, UUID osUuid, String tipoEvento, String motivo);
}
