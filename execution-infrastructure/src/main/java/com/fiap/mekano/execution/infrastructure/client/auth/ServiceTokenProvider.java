package com.fiap.mekano.execution.infrastructure.client.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

/**
 * Obtém e guarda em cache o token de serviço {@code service:execution} (RN-046, RN-063).
 *
 * <p>O token fica em cache até o seu {@code exp} (900 s), menos uma margem de segurança; o
 * segredo vem de configuração (Secrets Manager ou Secret do cluster) e nunca é logado.</p>
 */
@ApplicationScoped
public class ServiceTokenProvider {

    private static final Logger LOG = Logger.getLogger(ServiceTokenProvider.class);

    private final AuthServiceRestClient authClient;
    private final String identificador;
    private final Optional<String> segredo;
    private final Duration margem;
    private final Clock relogio;
    private final ObjectMapper mapper = new ObjectMapper();

    private String token;
    private Instant validoAte = Instant.MIN;

    /**
     * Cria o provedor.
     *
     * @param authClient     cliente da função de login
     * @param identificador  identificador do serviço
     * @param segredo        segredo do serviço (ausente = login impossível)
     * @param margemSegundos antecedência, em segundos, com que o token é renovado antes do {@code exp}
     */
    @Inject
    public ServiceTokenProvider(@RestClient AuthServiceRestClient authClient,
                                @ConfigProperty(name = "mekano.auth.service-id",
                                        defaultValue = "execution") String identificador,
                                @ConfigProperty(name = "mekano.auth.service-secret") Optional<String> segredo,
                                @ConfigProperty(name = "mekano.auth.token-margem-segundos",
                                        defaultValue = "30") long margemSegundos) {
        this(authClient, identificador, segredo, margemSegundos, Clock.systemUTC());
    }

    ServiceTokenProvider(AuthServiceRestClient authClient,
                         String identificador,
                         Optional<String> segredo,
                         long margemSegundos,
                         Clock relogio) {
        this.authClient = authClient;
        this.identificador = identificador;
        this.segredo = segredo.filter(s -> !s.isBlank());
        this.margem = Duration.ofSeconds(Math.max(0, margemSegundos));
        this.relogio = relogio;
    }

    /**
     * Devolve um token de serviço válido, renovando-o quando o cache expirou.
     *
     * @return JWT sem o prefixo {@code Bearer}
     * @throws ProcessingException quando o login falha ou o segredo não está configurado
     */
    public synchronized String token() {
        Instant agora = relogio.instant();
        if (token != null && agora.isBefore(validoAte)) {
            return token;
        }
        String segredoAtual = segredo.orElseThrow(() ->
                new ProcessingException("Segredo do serviço não configurado (mekano.auth.service-secret)"));
        TokenServicoResponse resposta;
        try {
            resposta = authClient.login(new LoginServicoRequest(identificador, segredoAtual));
        } catch (WebApplicationException ex) {
            int status = ex.getResponse() == null ? 0 : ex.getResponse().getStatus();
            LOG.errorf("Login de serviço recusado pela função de login (status=%d)", status);
            throw new ProcessingException("Login de serviço falhou (status " + status + ")");
        }
        if (resposta == null || resposta.accessToken() == null || resposta.accessToken().isBlank()) {
            throw new ProcessingException("Login de serviço sem access_token");
        }
        token = resposta.accessToken();
        validoAte = calcularValidade(resposta, agora).minus(margem);
        return token;
    }

    /** Descarta o token em cache (por exemplo, após {@code 401} do destino). */
    public synchronized void invalidar() {
        token = null;
        validoAte = Instant.MIN;
    }

    private Instant calcularValidade(TokenServicoResponse resposta, Instant agora) {
        Optional<Instant> exp = extrairExp(resposta.accessToken());
        if (exp.isPresent()) {
            return exp.get();
        }
        long segundos = resposta.expiresIn() == null ? 0 : resposta.expiresIn();
        return agora.plusSeconds(segundos);
    }

    private Optional<Instant> extrairExp(String jwt) {
        try {
            String[] partes = jwt.split("\\.");
            if (partes.length < 2) {
                return Optional.empty();
            }
            JsonNode payload = mapper.readTree(Base64.getUrlDecoder().decode(partes[1]));
            JsonNode exp = payload.get("exp");
            return exp != null && exp.canConvertToLong()
                    ? Optional.of(Instant.ofEpochSecond(exp.asLong()))
                    : Optional.empty();
        } catch (Exception ex) {
            return Optional.empty();
        }
    }
}
