package com.fiap.mekano.execution.rest.exception;

import com.fiap.mekano.execution.rest.dto.ErroResponse;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import org.jboss.logging.Logger;

/**
 * Converte falhas inesperadas em {@code application/problem+json} com status {@code 500}.
 */
@Provider
public class ErroInesperadoMapper implements ExceptionMapper<Exception> {

    private static final Logger LOG = Logger.getLogger(ErroInesperadoMapper.class);

    @Context
    UriInfo uriInfo;

    @Override
    public Response toResponse(Exception exception) {
        if (exception instanceof WebApplicationException webException) {
            return webException.getResponse();
        }
        LOG.error("Erro inesperado no processamento da requisição", exception);

        ErroResponse erro = new ErroResponse(
                "https://mekano.local/errors/erro-interno",
                "Erro interno",
                500,
                "Falha inesperada ao processar a requisição",
                uriInfo == null ? null : uriInfo.getRequestUri().toString());

        return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                .type("application/problem+json")
                .entity(erro)
                .build();
    }
}
