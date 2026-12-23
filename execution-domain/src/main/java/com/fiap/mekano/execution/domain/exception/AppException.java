package com.fiap.mekano.execution.domain.exception;

import lombok.Getter;

/**
 * Exceção de negócio do Execution Service.
 *
 * <p>Carrega o status HTTP e o tipo (RFC 7807) que devem ser expostos pela camada REST.</p>
 */
@Getter
public class AppException extends RuntimeException {

    private static final String BASE_TIPO = "https://mekano.local/errors/";

    private final int status;
    private final String tipo;

    /**
     * Cria a exceção com status e detalhe.
     *
     * @param status status HTTP a ser devolvido
     * @param tipo   URI do tipo do problema
     * @param detail mensagem de domínio em PT-BR
     */
    public AppException(int status, String tipo, String detail) {
        super(detail);
        this.status = status;
        this.tipo = tipo;
    }

    /**
     * Requisição inválida ({@code 400}).
     *
     * @param detail detalhe do erro
     * @return exceção configurada
     */
    public static AppException requisicaoInvalida(String detail) {
        return new AppException(400, BASE_TIPO + "requisicao-invalida", detail);
    }

    /**
     * Recurso não encontrado ({@code 404}).
     *
     * @param detail detalhe do erro
     * @return exceção configurada
     */
    public static AppException naoEncontrado(String detail) {
        return new AppException(404, BASE_TIPO + "nao-encontrado", detail);
    }

    /**
     * Conflito de estado/dados ({@code 409}).
     *
     * @param detail detalhe do erro
     * @return exceção configurada
     */
    public static AppException conflito(String detail) {
        return new AppException(409, BASE_TIPO + "conflito", detail);
    }

    /**
     * Acesso negado ({@code 403}).
     *
     * @param detail detalhe do erro
     * @return exceção configurada
     */
    public static AppException proibido(String detail) {
        return new AppException(403, BASE_TIPO + "acesso-negado", detail);
    }

    /**
     * Serviço dependente indisponível ({@code 503}).
     *
     * @param detail detalhe do erro
     * @return exceção configurada
     */
    public static AppException indisponivel(String detail) {
        return new AppException(503, BASE_TIPO + "servico-indisponivel", detail);
    }

    /**
     * Transição de estado inválida ({@code 409}, ERR-066; a ADR-004 migra o antigo 422).
     *
     * @param detail detalhe do erro
     * @return exceção configurada
     */
    public static AppException transicaoInvalida(String detail) {
        return new AppException(409, BASE_TIPO + "transicao-invalida", detail);
    }

    /**
     * Conflito de concorrência otimista ({@code 409}): a execução foi alterada por outra
     * operação entre a leitura e a gravação.
     *
     * @param detail detalhe do erro
     * @return exceção configurada
     */
    public static AppException concorrencia(String detail) {
        return new AppException(409, BASE_TIPO + "concorrencia", detail);
    }
}
