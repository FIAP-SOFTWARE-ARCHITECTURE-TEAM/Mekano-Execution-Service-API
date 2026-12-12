package com.fiap.mekano.execution.infrastructure.client.os;

import java.util.UUID;

/**
 * Item do diagnóstico enviado ao OS.
 *
 * @param referenciaUuid identificador da peça/serviço no catálogo
 * @param tipo           {@code PECA} ou {@code SERVICO}
 * @param quantidade     quantidade solicitada
 */
public record ItemDiagnosticoOsRequest(UUID referenciaUuid, String tipo, int quantidade) {
}
