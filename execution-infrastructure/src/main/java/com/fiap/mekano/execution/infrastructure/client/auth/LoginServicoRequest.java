package com.fiap.mekano.execution.infrastructure.client.auth;

/**
 * Corpo de {@code POST /auth/token/servico} (API_CONTRACTS.md §10.2).
 *
 * @param identificador identificador do serviço ({@code execution})
 * @param segredo       segredo do serviço (nunca é logado)
 */
public record LoginServicoRequest(String identificador, String segredo) {

    @Override
    public String toString() {
        return "LoginServicoRequest[identificador=" + identificador + ", segredo=***]";
    }
}
