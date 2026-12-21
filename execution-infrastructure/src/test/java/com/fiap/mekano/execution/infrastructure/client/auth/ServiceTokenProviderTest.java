package com.fiap.mekano.execution.infrastructure.client.auth;

import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.MultivaluedMap;
import jakarta.ws.rs.core.Response;
import org.jboss.logging.MDC;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Login de serviço (RN-063): cache até o {@code exp} e cabeçalhos de autenticação e correlação. */
class ServiceTokenProviderTest {

    private static final Instant T0 = Instant.parse("2026-12-20T12:00:00Z");

    private AuthServiceRestClient auth;
    private MutableClock relogio;

    @BeforeEach
    void setUp() {
        auth = mock(AuthServiceRestClient.class);
        relogio = new MutableClock(T0);
    }

    @AfterEach
    void limpar() {
        MDC.remove("correlationId");
    }

    private ServiceTokenProvider provedor(Optional<String> segredo) {
        return new ServiceTokenProvider(auth, "execution", segredo, 30, relogio);
    }

    private static String jwtComExp(Instant exp) {
        String payload = "{\"sub\":\"execution\",\"exp\":" + exp.getEpochSecond() + "}";
        return "e30." + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + ".assinatura";
    }

    @Test
    void deveLogarComIdentificadorESegredoEReutilizarOTokenAteOExp() {
        when(auth.login(any())).thenReturn(new TokenServicoResponse(jwtComExp(T0.plusSeconds(900)), "Bearer", 900L));
        ServiceTokenProvider tokens = provedor(Optional.of("segredo-x"));

        String primeiro = tokens.token();
        relogio.avancar(Duration.ofSeconds(800));
        String segundo = tokens.token();

        assertThat(segundo).isEqualTo(primeiro);
        ArgumentCaptor<LoginServicoRequest> captor = ArgumentCaptor.forClass(LoginServicoRequest.class);
        verify(auth, times(1)).login(captor.capture());
        assertThat(captor.getValue().identificador()).isEqualTo("execution");
        assertThat(captor.getValue().segredo()).isEqualTo("segredo-x");
        assertThat(captor.getValue().toString()).doesNotContain("segredo-x");
    }

    @Test
    void deveRenovarQuandoOTokenEntraNaMargemDoExp() {
        when(auth.login(any()))
                .thenReturn(new TokenServicoResponse(jwtComExp(T0.plusSeconds(900)) + "1", "Bearer", 900L))
                .thenReturn(new TokenServicoResponse(jwtComExp(T0.plusSeconds(1800)) + "2", "Bearer", 900L));
        ServiceTokenProvider tokens = provedor(Optional.of("s"));

        tokens.token();
        relogio.avancar(Duration.ofSeconds(871)); // faltam 29 s: dentro da margem de 30 s
        String renovado = tokens.token();

        assertThat(renovado).endsWith("2");
        verify(auth, times(2)).login(any());
    }

    @Test
    void deveUsarExpiresInQuandoOTokenNaoTemExp() {
        when(auth.login(any())).thenReturn(new TokenServicoResponse("opaco", "Bearer", 100L));
        ServiceTokenProvider tokens = provedor(Optional.of("s"));

        tokens.token();
        relogio.avancar(Duration.ofSeconds(60));
        tokens.token();
        verify(auth, times(1)).login(any());

        relogio.avancar(Duration.ofSeconds(20)); // 80 s > 100 - 30
        tokens.token();
        verify(auth, times(2)).login(any());
    }

    @Test
    void deveRenovarAposInvalidar() {
        when(auth.login(any())).thenReturn(new TokenServicoResponse(jwtComExp(T0.plusSeconds(900)), "Bearer", 900L));
        ServiceTokenProvider tokens = provedor(Optional.of("s"));

        tokens.token();
        tokens.invalidar();
        tokens.token();

        verify(auth, times(2)).login(any());
    }

    @Test
    void naoDeveLogarSemSegredoConfigurado() {
        ServiceTokenProvider tokens = provedor(Optional.empty());

        assertThatThrownBy(tokens::token).isInstanceOf(ProcessingException.class);
        verify(auth, never()).login(any());
    }

    @Test
    void deveFalharSemVazarOSegredoQuandoOLoginERecusado() {
        when(auth.login(any())).thenThrow(new WebApplicationException(Response.status(401).build()));
        ServiceTokenProvider tokens = provedor(Optional.of("segredo-x"));

        assertThatThrownBy(tokens::token).isInstanceOf(ProcessingException.class)
                .hasMessageContaining("401").hasMessageNotContaining("segredo-x");
    }

    @Test
    void deveFalharQuandoARespostaNaoTrazAccessToken() {
        when(auth.login(any())).thenReturn(new TokenServicoResponse(" ", "Bearer", 900L));

        assertThatThrownBy(() -> provedor(Optional.of("s")).token()).isInstanceOf(ProcessingException.class);
    }

    @Test
    void deveMontarBearerECorrelationIdNosCabecalhosDoCliente() {
        when(auth.login(any())).thenReturn(new TokenServicoResponse(jwtComExp(T0.plusSeconds(900)), "Bearer", 900L));
        ServiceAuthHeadersFactory fabrica = new ServiceAuthHeadersFactory(provedor(Optional.of("s")));
        MDC.put("correlationId", "corr-9");

        MultivaluedMap<String, String> cabecalhos = fabrica.update(new MultivaluedHashMap<>(),
                new MultivaluedHashMap<>());

        assertThat(cabecalhos.getFirst("Authorization")).startsWith("Bearer e30.");
        assertThat(cabecalhos.getFirst("X-Correlation-Id")).isEqualTo("corr-9");
    }

    @Test
    void deveGerarCorrelationIdForaDeUmaRequisicao() {
        when(auth.login(any())).thenReturn(new TokenServicoResponse(jwtComExp(T0.plusSeconds(900)), "Bearer", 900L));
        ServiceAuthHeadersFactory fabrica = new ServiceAuthHeadersFactory(provedor(Optional.of("s")));

        MultivaluedMap<String, String> cabecalhos = fabrica.update(new MultivaluedHashMap<>(),
                new MultivaluedHashMap<>());

        assertThat(cabecalhos.getFirst("X-Correlation-Id")).isNotBlank();
    }

    /** Relógio de teste avançável. */
    private static final class MutableClock extends Clock {
        private Instant agora;

        MutableClock(Instant inicio) {
            this.agora = inicio;
        }

        void avancar(Duration duracao) {
            agora = agora.plus(duracao);
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return agora;
        }
    }
}
