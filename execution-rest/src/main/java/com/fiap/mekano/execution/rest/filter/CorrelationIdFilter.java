package com.fiap.mekano.execution.rest.filter;

import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import org.jboss.logging.MDC;
import org.jboss.resteasy.reactive.server.ServerRequestFilter;
import org.jboss.resteasy.reactive.server.ServerResponseFilter;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Lê (ou gera) o {@code X-Correlation-Id}, coloca-o no MDC para os logs JSON e o devolve na
 * resposta (RN-056). O MDC também alimenta o cabeçalho das chamadas ao OS Service.
 */
public class CorrelationIdFilter {

    /** Nome do cabeçalho de correlação. */
    public static final String CABECALHO = "X-Correlation-Id";

    /** Chave do MDC lida pelo formato de log e pelo cliente do OS. */
    public static final String MDC_CHAVE = "correlationId";

    private static final String PROPRIEDADE = CorrelationIdFilter.class.getName() + ".id";
    private static final Pattern VALIDO = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    /**
     * Define o identificador de correlação da requisição.
     *
     * @param contexto contexto da requisição
     */
    @ServerRequestFilter(preMatching = true)
    public void entrada(ContainerRequestContext contexto) {
        String recebido = contexto.getHeaderString(CABECALHO);
        String id = recebido != null && VALIDO.matcher(recebido).matches()
                ? recebido
                : UUID.randomUUID().toString();
        contexto.setProperty(PROPRIEDADE, id);
        MDC.put(MDC_CHAVE, id);
    }

    /**
     * Devolve o identificador na resposta e limpa o MDC.
     *
     * @param requisicao contexto da requisição
     * @param resposta   contexto da resposta
     */
    @ServerResponseFilter
    public void saida(ContainerRequestContext requisicao, ContainerResponseContext resposta) {
        Object id = requisicao.getProperty(PROPRIEDADE);
        if (id != null) {
            resposta.getHeaders().putSingle(CABECALHO, id.toString());
        }
        MDC.remove(MDC_CHAVE);
    }
}
