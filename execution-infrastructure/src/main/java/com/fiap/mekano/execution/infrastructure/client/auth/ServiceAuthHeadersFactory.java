package com.fiap.mekano.execution.infrastructure.client.auth;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.MultivaluedMap;
import org.eclipse.microprofile.rest.client.ext.ClientHeadersFactory;
import org.jboss.logging.MDC;

import java.util.UUID;

/**
 * Acrescenta às chamadas ao OS Service o token de serviço ({@code Authorization: Bearer}) e o
 * {@code X-Correlation-Id} da requisição corrente (RN-046, RN-056).
 */
@ApplicationScoped
public class ServiceAuthHeadersFactory implements ClientHeadersFactory {

    /** Chave do MDC com o identificador de correlação. */
    public static final String MDC_CORRELATION_ID = "correlationId";

    /** Cabeçalho de correlação. */
    public static final String CABECALHO_CORRELACAO = "X-Correlation-Id";

    private final ServiceTokenProvider tokens;

    /**
     * Cria a fábrica.
     *
     * @param tokens provedor do token de serviço
     */
    @Inject
    public ServiceAuthHeadersFactory(ServiceTokenProvider tokens) {
        this.tokens = tokens;
    }

    @Override
    public MultivaluedMap<String, String> update(MultivaluedMap<String, String> incomingHeaders,
                                                 MultivaluedMap<String, String> clientOutgoingHeaders) {
        MultivaluedMap<String, String> headers = new MultivaluedHashMap<>();
        headers.putSingle("Authorization", "Bearer " + tokens.token());
        Object correlacao = MDC.get(MDC_CORRELATION_ID);
        headers.putSingle(CABECALHO_CORRELACAO, correlacao == null
                ? UUID.randomUUID().toString()
                : correlacao.toString());
        return headers;
    }
}
