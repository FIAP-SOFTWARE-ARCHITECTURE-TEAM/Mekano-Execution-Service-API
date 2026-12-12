package com.fiap.mekano.execution.rest.dto;

/**
 * Erro no formato {@code application/problem+json} (RFC 7807).
 *
 * @param type     URI do tipo do problema
 * @param title    título curto
 * @param status   status HTTP
 * @param detail   detalhe do erro
 * @param instance URI da requisição
 */
public record ErroResponse(String type, String title, int status, String detail, String instance) {
}
