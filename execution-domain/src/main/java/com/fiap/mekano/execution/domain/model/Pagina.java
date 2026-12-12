package com.fiap.mekano.execution.domain.model;

import java.util.List;

/**
 * Resultado paginado genérico.
 *
 * @param content       itens da página
 * @param page          número da página (0-based)
 * @param size          tamanho da página
 * @param totalElements total de elementos
 * @param <T>           tipo do item
 */
public record Pagina<T>(List<T> content, int page, int size, long totalElements) {

    /**
     * Normaliza os valores do resultado.
     */
    public Pagina {
        content = content == null ? List.of() : List.copyOf(content);
        page = Math.max(page, 0);
        size = Math.max(size, 0);
    }

    /**
     * Total de páginas considerando o tamanho informado.
     *
     * @return total de páginas
     */
    public int totalPages() {
        return size <= 0 ? 0 : (int) Math.ceil((double) totalElements / size);
    }

    /**
     * Página vazia.
     *
     * @param page número da página
     * @param size tamanho da página
     * @param <T>  tipo do item
     * @return página sem conteúdo
     */
    public static <T> Pagina<T> vazia(int page, int size) {
        return new Pagina<>(List.of(), page, size, 0);
    }
}
