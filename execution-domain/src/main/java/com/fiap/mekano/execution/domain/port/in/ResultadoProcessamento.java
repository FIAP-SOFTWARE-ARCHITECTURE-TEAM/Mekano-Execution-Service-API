package com.fiap.mekano.execution.domain.port.in;

/**
 * Resultado do processamento de um evento inbound.
 */
public enum ResultadoProcessamento {

    /** Evento processado com sucesso. */
    PROCESSADO,

    /** Evento repetido; nada foi alterado. */
    DUPLICADO,

    /** Evento conhecido mas sem efeito (estado ausente ou fora de ordem). */
    IGNORADO
}
