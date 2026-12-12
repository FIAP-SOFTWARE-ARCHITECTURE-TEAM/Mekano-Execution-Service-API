package com.fiap.mekano.execution.rest.dto;

import com.fiap.mekano.execution.domain.model.Pagina;

import java.util.List;
import java.util.function.Function;

/**
 * Envelope paginado das respostas REST.
 *
 * @param content       itens da página
 * @param page          página (0-based)
 * @param size          tamanho da página
 * @param totalElements total de elementos
 * @param totalPages    total de páginas
 * @param <T>           tipo do item
 */
public record PaginaResponse<T>(List<T> content,
                                int page,
                                int size,
                                long totalElements,
                                int totalPages) {

    /**
     * Converte uma página de domínio aplicando um mapper aos itens.
     *
     * @param pagina página de domínio
     * @param mapper conversor de item
     * @param <D>    tipo de domínio
     * @param <R>    tipo de resposta
     * @return envelope paginado
     */
    public static <D, R> PaginaResponse<R> de(Pagina<D> pagina, Function<D, R> mapper) {
        List<R> content = pagina.content().stream().map(mapper).toList();
        return new PaginaResponse<>(content, pagina.page(), pagina.size(),
                pagina.totalElements(), pagina.totalPages());
    }
}
