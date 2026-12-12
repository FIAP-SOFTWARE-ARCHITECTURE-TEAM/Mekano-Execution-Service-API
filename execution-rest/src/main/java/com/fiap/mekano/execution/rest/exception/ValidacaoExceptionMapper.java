package com.fiap.mekano.execution.rest.exception;

import com.fiap.mekano.execution.rest.dto.ErroResponse;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

import java.util.stream.Collectors;

/**
 * Converte falhas de Bean Validation em {@code application/problem+json} com status {@code 400}.
 */
@Provider
public class ValidacaoExceptionMapper implements ExceptionMapper<ConstraintViolationException> {

    @Context
    UriInfo uriInfo;

    @Override
    public Response toResponse(ConstraintViolationException exception) {
        String detalhe = exception.getConstraintViolations().stream()
                .map(this::descrever)
                .sorted()
                .collect(Collectors.joining("; "));

        ErroResponse erro = new ErroResponse(
                "https://mekano.local/errors/requisicao-invalida",
                "Requisição inválida",
                400,
                detalhe.isBlank() ? "Dados de entrada inválidos" : detalhe,
                uriInfo == null ? null : uriInfo.getRequestUri().toString());

        return Response.status(Response.Status.BAD_REQUEST)
                .type("application/problem+json")
                .entity(erro)
                .build();
    }

    private String descrever(ConstraintViolation<?> violacao) {
        String caminho = violacao.getPropertyPath() == null ? null : violacao.getPropertyPath().toString();
        return caminho == null || caminho.isBlank()
                ? violacao.getMessage()
                : caminho + ": " + violacao.getMessage();
    }
}
