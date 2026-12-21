package com.fiap.mekano.execution.infrastructure.client.os;

import java.util.UUID;

/**
 * Resposta de {@code GET /api/v1/os/{id}/status}.
 *
 * @param uuid   identificador da OS
 * @param status status atual no OS
 */
public record OsStatusResponse(UUID uuid, String status) {
}
