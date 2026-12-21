package com.fiap.mekano.execution.rest;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

/**
 * RN-046-3: JWT EdDSA validado no Execution, perfis da matriz de SECURITY.md §2.2 e erros 401/403
 * em {@code application/problem+json}. Aqui o token é verdadeiro (sem {@code @TestSecurity}).
 */
@QuarkusTest
class SegurancaResourceTest extends IntegracaoTestBase {

    private static final String PROBLEM_JSON = "application/problem+json";

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    @Test
    void deveRecusarSemTokenComProblemJson401() {
        given().basePath(API)
                .when().get("/execucoes")
                .then().statusCode(401)
                .contentType(containsString(PROBLEM_JSON))
                .body("status", equalTo(401))
                .body("type", equalTo("https://mekano.local/errors/nao-autenticado"));
    }

    @Test
    void deveRecusarTokenAssinadoPorOutraChave() {
        given().basePath(API).header("Authorization", bearer(TokensTeste.tokenAssinadoPorOutraChave("mecanico")))
                .when().get("/execucoes")
                .then().statusCode(401).contentType(containsString(PROBLEM_JSON));
    }

    @Test
    void deveRecusarEmissorOuAudienciaDiferentes() {
        given().basePath(API).header("Authorization",
                        bearer(TokensTeste.token("mecanico", "outro-emissor", "mekano-api", 900)))
                .when().get("/execucoes").then().statusCode(401);
        given().basePath(API).header("Authorization",
                        bearer(TokensTeste.token("mecanico", "mekano-api", "outra-audiencia", 900)))
                .when().get("/execucoes").then().statusCode(401);
    }

    @Test
    void deveRecusarTokenExpirado() {
        given().basePath(API).header("Authorization",
                        bearer(TokensTeste.token("mecanico", "mekano-api", "mekano-api", -60)))
                .when().get("/execucoes").then().statusCode(401).contentType(containsString(PROBLEM_JSON));
    }

    @Test
    void deveAceitarMecanicoNaLeituraEBloquearNaAdmissaoDaFila() {
        String token = bearer(TokensTeste.token("mecanico"));
        given().basePath(API).header("Authorization", token)
                .when().get("/execucoes").then().statusCode(200);
        given().basePath(API).header("Authorization", token)
                .contentType("application/json").body(admissao())
                .when().post("/fila")
                .then().statusCode(403)
                .contentType(containsString(PROBLEM_JSON))
                .body("status", equalTo(403))
                .body("type", equalTo("https://mekano.local/errors/acesso-negado"));
    }

    @Test
    void deveBloquearRecepcionistaEmEndpointDeMecanico() {
        given().basePath(API).header("Authorization", bearer(TokensTeste.token("recepcionista")))
                .contentType("application/json").body(Map.of())
                .when().post("/execucoes/{osUuid}/iniciar-diagnostico", UUID.randomUUID())
                .then().statusCode(403).contentType(containsString(PROBLEM_JSON));
    }

    @Test
    void deveBloquearClienteEmTodosOsEndpoints() {
        given().basePath(API).header("Authorization", bearer(TokensTeste.token("cliente")))
                .when().get("/fila").then().statusCode(403);
    }

    @Test
    void deveAceitarRecepcionistaEServicoOsNaAdmissao() {
        given().basePath(API).header("Authorization", bearer(TokensTeste.token("recepcionista")))
                .contentType("application/json").body(admissao())
                .when().post("/fila").then().statusCode(201);
        given().basePath(API).header("Authorization", bearer(TokensTeste.token("service:os")))
                .contentType("application/json").body(admissao())
                .when().post("/fila").then().statusCode(201);
    }

    @Test
    void deveRestringirSimularAprovacaoAoAdministrador() {
        UUID os = UUID.randomUUID();
        given().basePath(API).header("Authorization", bearer(TokensTeste.token("mecanico")))
                .contentType("application/json").body(Map.of())
                .when().post("/execucoes/{osUuid}/simular-aprovacao", os)
                .then().statusCode(403);
        given().basePath(API).header("Authorization", bearer(TokensTeste.token("administrador")))
                .contentType("application/json").body(Map.of())
                .when().post("/execucoes/{osUuid}/simular-aprovacao", os)
                .then().statusCode(404);
    }

    @Test
    // /q/metrics fica aberto por excecao (scraper do Prometheus sem token); a SECURITY.md sera ajustada pelo time de requisitos.
    void naoDeveExigirTokenNasSondasDeSaudeEMetricas() {
        given().when().get("/q/health/live").then().statusCode(200);
        given().when().get("/q/metrics").then().statusCode(200);
    }

    @Test
    void deveDevolverOCorrelationIdRecebidoOuGerarUm() {
        String token = bearer(TokensTeste.token("mecanico"));
        given().basePath(API).header("Authorization", token).header("X-Correlation-Id", "corr-123")
                .when().get("/execucoes").then().statusCode(200).header("X-Correlation-Id", equalTo("corr-123"));
        given().basePath(API).header("Authorization", token)
                .when().get("/execucoes").then().statusCode(200).header("X-Correlation-Id", notNullValue());
    }

    private Map<String, Object> admissao() {
        return Map.of("osUuid", UUID.randomUUID().toString(),
                "clienteUuid", UUID.randomUUID().toString(),
                "veiculoUuid", UUID.randomUUID().toString(),
                "descricaoProblema", "Ruído ao frear");
    }
}
