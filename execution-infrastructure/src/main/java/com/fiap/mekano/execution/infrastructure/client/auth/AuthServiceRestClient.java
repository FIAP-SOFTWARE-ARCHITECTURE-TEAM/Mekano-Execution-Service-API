package com.fiap.mekano.execution.infrastructure.client.auth;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/**
 * Cliente REST da função de login do Mekano-Serverless (RN-063).
 */
@RegisterRestClient(configKey = "auth-service")
@Path("/auth/token")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public interface AuthServiceRestClient {

    /**
     * Obtém o token de serviço.
     *
     * @param request identificador e segredo do serviço
     * @return token e validade
     */
    @POST
    @Path("/servico")
    TokenServicoResponse login(LoginServicoRequest request);
}
