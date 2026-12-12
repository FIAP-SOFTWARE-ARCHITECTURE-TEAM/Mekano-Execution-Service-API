package com.fiap.mekano.execution.domain.port.out;

import java.time.LocalDateTime;

/**
 * Porta de relógio para permitir testes determinísticos.
 */
public interface RelogioPort {

    /**
     * Instante atual.
     *
     * @return data/hora local
     */
    LocalDateTime agora();
}
