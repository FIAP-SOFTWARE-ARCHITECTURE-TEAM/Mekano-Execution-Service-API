package com.fiap.mekano.execution.infrastructure.client.os;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import com.fiap.mekano.execution.infrastructure.client.auth.ServiceAuthHeadersFactory;
import org.eclipse.microprofile.rest.client.annotation.RegisterClientHeaders;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import java.util.UUID;

/**
 * Cliente REST do OS Service.
 *
 * <p>Toda chamada leva o token de serviço {@code service:execution} (RN-046) e o
 * {@code X-Correlation-Id}, acrescentados por {@link ServiceAuthHeadersFactory}.</p>
 */
@RegisterRestClient(configKey = "os-service")
@RegisterClientHeaders(ServiceAuthHeadersFactory.class)
@Path("/api/v1/os")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public interface OsServiceRestClient {

    /**
     * Consulta o status atual da OS.
     *
     * @param id identificador da OS
     * @return status retornado pelo OS
     */
    @GET
    @Path("/{id}/status")
    OsStatusResponse consultarStatus(@PathParam("id") UUID id);

    /**
     * Solicita o início do diagnóstico ({@code RECEBIDA → EM_DIAGNOSTICO}).
     *
     * @param id identificador da OS
     */
    @PUT
    @Path("/{id}/iniciar-diagnostico")
    void iniciarDiagnostico(@PathParam("id") UUID id);

    /**
     * Solicita a finalização do diagnóstico ({@code EM_DIAGNOSTICO → AGUARDANDO_APROVACAO}).
     *
     * @param id      identificador da OS
     * @param request descrição e itens sugeridos
     */
    @PUT
    @Path("/{id}/finalizar-diagnostico")
    void finalizarDiagnostico(@PathParam("id") UUID id, DiagnosticoOsRequest request);

    /**
     * Solicita o início da execução ({@code AGUARDANDO_EXECUCAO → EM_EXECUCAO}).
     *
     * @param id      identificador da OS
     * @param request mecânico e observação
     */
    @PUT
    @Path("/{id}/iniciar-execucao")
    void iniciarExecucao(@PathParam("id") UUID id, IniciarExecucaoOsRequest request);
}
