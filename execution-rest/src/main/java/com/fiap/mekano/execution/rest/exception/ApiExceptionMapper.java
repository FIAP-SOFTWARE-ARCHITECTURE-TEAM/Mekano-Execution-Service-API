package com.fiap.mekano.execution.rest.exception;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.rest.dto.ErroResponse;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

/**
 * Converte {@link AppException} em {@code application/problem+json} (RFC 7807).
 */
@Provider
public class ApiExceptionMapper implements ExceptionMapper<AppException> {

    @Context
    UriInfo uriInfo;

    @Override
    public Response toResponse(AppException exception) {
        ErroResponse erro = new ErroResponse(
                exception.getTipo(),
                titulo(exception.getStatus()),
                exception.getStatus(),
                exception.getMessage(),
                uriInfo == null ? null : uriInfo.getRequestUri().toString());

        return Response.status(exception.getStatus())
                .type("application/problem+json")
                .entity(erro)
                .build();
    }

    private String titulo(int status) {
        return switch (status) {
            case 400 -> "Requisição inválida";
            case 403 -> "Acesso negado";
            case 404 -> "Não encontrado";
            case 409 -> "Conflito";
            case 422 -> "Transição inválida";
            case 503 -> "Serviço indisponível";
            default -> "Erro";
        };
    }
}
