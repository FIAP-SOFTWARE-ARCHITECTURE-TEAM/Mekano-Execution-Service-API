package com.fiap.mekano.execution.rest.exception;

import com.fiap.mekano.execution.rest.dto.ErroResponse;
import io.quarkus.security.AuthenticationFailedException;
import io.quarkus.security.ForbiddenException;
import io.quarkus.security.UnauthorizedException;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

/**
 * Converte as falhas de segurança em {@code application/problem+json} (RN-046): token ausente ou
 * inválido responde {@code 401} (ERR-070) e perfil sem permissão, {@code 403} (ERR-071).
 */
public class SegurancaExceptionMapper {

    private static final String BASE_TIPO = "https://mekano.local/errors/";
    private static final String MENSAGEM_401 = "Token ausente, inválido ou expirado";
    private static final String MENSAGEM_403 = "Perfil sem permissão para este endpoint";

    /**
     * Token ausente.
     *
     * @param ex      exceção de segurança
     * @param uriInfo requisição corrente
     * @return resposta {@code 401}
     */
    @ServerExceptionMapper
    public Response naoAutorizado(UnauthorizedException ex, UriInfo uriInfo) {
        return resposta(401, "nao-autenticado", "Não autenticado", MENSAGEM_401, uriInfo);
    }

    /**
     * Token presente, mas inválido (assinatura, emissor, audiência ou validade).
     *
     * @param ex      exceção de autenticação
     * @param uriInfo requisição corrente
     * @return resposta {@code 401}
     */
    @ServerExceptionMapper
    public Response autenticacaoFalhou(AuthenticationFailedException ex, UriInfo uriInfo) {
        return resposta(401, "nao-autenticado", "Não autenticado", MENSAGEM_401, uriInfo);
    }

    /**
     * Perfil sem permissão.
     *
     * @param ex      exceção de autorização
     * @param uriInfo requisição corrente
     * @return resposta {@code 403}
     */
    @ServerExceptionMapper
    public Response proibido(ForbiddenException ex, UriInfo uriInfo) {
        return resposta(403, "acesso-negado", "Acesso negado", MENSAGEM_403, uriInfo);
    }

    private Response resposta(int status, String tipo, String titulo, String detalhe, UriInfo uriInfo) {
        ErroResponse erro = new ErroResponse(BASE_TIPO + tipo, titulo, status, detalhe,
                uriInfo == null ? null : uriInfo.getRequestUri().toString());
        Response.ResponseBuilder resposta = Response.status(status)
                .type("application/problem+json")
                .entity(erro);
        if (status == 401) {
            resposta.header("WWW-Authenticate", "Bearer");
        }
        return resposta.build();
    }
}
