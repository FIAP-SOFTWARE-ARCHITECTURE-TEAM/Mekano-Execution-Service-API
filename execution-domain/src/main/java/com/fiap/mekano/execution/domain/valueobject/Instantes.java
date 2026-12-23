package com.fiap.mekano.execution.domain.valueobject;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Formatação dos instantes UTC com largura fixa, usada nas chaves e nos atributos do DynamoDB.
 *
 * <p>A largura fixa (microssegundos) faz a ordem lexicográfica coincidir com a ordem
 * cronológica, requisito da {@code FILA_ORDEM} (DATA_MODEL §2.5.1).</p>
 */
public final class Instantes {

    private static final DateTimeFormatter FORMATO =
            DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSS'Z'");

    private static final DateTimeFormatter FORMATO_CONTRATO =
            DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss'Z'");

    private Instantes() {
    }

    /**
     * Formata o instante (já em UTC) no formato dos contratos (API_CONTRACTS §6.1), usado nos
     * eventos publicados: sem fração de segundo (truncada) e com sufixo {@code Z}.
     *
     * @param instante instante em UTC
     * @return texto no formato {@code 2026-12-20T10:15:30Z}
     */
    public static String formatarContrato(LocalDateTime instante) {
        return instante == null ? null : FORMATO_CONTRATO.format(instante);
    }

    /**
     * Formata o instante (já em UTC) em ISO-8601 de largura fixa.
     *
     * @param instante instante em UTC
     * @return texto no formato {@code 2026-12-20T10:15:30.123456Z}
     */
    public static String formatar(LocalDateTime instante) {
        return instante == null ? null : FORMATO.format(instante);
    }

    /**
     * Interpreta um texto produzido por {@link #formatar(LocalDateTime)}.
     *
     * @param texto texto ISO-8601 de largura fixa
     * @return instante em UTC ou {@code null} quando o texto é nulo ou vazio
     */
    public static LocalDateTime interpretar(String texto) {
        return texto == null || texto.isBlank() ? null : LocalDateTime.parse(texto, FORMATO);
    }
}
