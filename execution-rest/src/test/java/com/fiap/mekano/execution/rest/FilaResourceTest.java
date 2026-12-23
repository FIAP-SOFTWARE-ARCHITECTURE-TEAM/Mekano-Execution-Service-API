package com.fiap.mekano.execution.rest;

import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;

@QuarkusTest
@TestSecurity(user = "teste", roles = {"recepcionista", "mecanico", "administrador"})
class FilaResourceTest extends IntegracaoTestBase {

    @jakarta.inject.Inject
    com.fiap.mekano.execution.domain.port.in.ProcessarEventoOsUseCase processarEvento;

    @Test
    void deveAdmitirConsultarEListar() {
        UUID osUuid = novoUuid();
        UUID clienteUuid = novoUuid();
        UUID veiculoUuid = novoUuid();

        ValidatableResponse criada = admitir(osUuid, clienteUuid, veiculoUuid, "Ruído ao frear", 3)
                .statusCode(201)
                .body("osUuid", equalTo(osUuid.toString()))
                .body("status", equalTo("AGUARDANDO_DIAGNOSTICO"))
                .body("fase", equalTo("DIAGNOSTICO"))
                .body("prioridade", equalTo(3))
                .body("posicao", equalTo(1))
                .body("tempoEsperaMinutos", notNullValue())
                .body("execucaoUuid", notNullValue());

        String execucaoUuid = criada.extract().jsonPath().getString("execucaoUuid");

        admitir(osUuid, clienteUuid, veiculoUuid, "Ruído ao frear", 3)
                .statusCode(200)
                .body("execucaoUuid", equalTo(execucaoUuid));

        assertThat(contar("execucoes")).isEqualTo(1);
        assertThat(contar("execucao_eventos")).isEqualTo(1);

        given().basePath(API)
                .when().get("/fila/{osUuid}", osUuid)
                .then().statusCode(200)
                .body("osUuid", equalTo(osUuid.toString()));

        given().basePath(API)
                .queryParam("fase", "DIAGNOSTICO")
                .when().get("/fila")
                .then().statusCode(200)
                .body("totalElements", equalTo(1))
                .body("content", hasSize(1));
    }

    @Test
    void deveRetornarConflitoQuandoDadosDiverge() {
        UUID osUuid = novoUuid();
        admitir(osUuid, 5).statusCode(201);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("osUuid", osUuid);
        body.put("clienteUuid", novoUuid());
        body.put("veiculoUuid", novoUuid());
        body.put("descricaoProblema", "Outro problema");

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(body)
                .when().post("/fila")
                .then().statusCode(409)
                .body("status", equalTo(409));
    }

    @Test
    void deveOrdenarPorPrioridadeEOrdemDeEntrada() {
        UUID os1 = novoUuid();
        UUID os2 = novoUuid();
        UUID os3 = novoUuid();

        admitir(os1, 9).statusCode(201);
        admitir(os2, 9).statusCode(201);
        admitir(os3, 5).statusCode(201);

        given().basePath(API)
                .when().get("/fila")
                .then().statusCode(200)
                .body("totalElements", equalTo(3))
                .body("content[0].osUuid", equalTo(os1.toString()))
                .body("content[0].posicao", equalTo(1))
                .body("content[1].osUuid", equalTo(os2.toString()))
                .body("content[1].posicao", equalTo(2))
                .body("content[2].osUuid", equalTo(os3.toString()))
                .body("content[2].posicao", equalTo(3));
    }

    @Test
    void deveAlterarPrioridadeReposicionandoNaFila() {
        UUID osPadrao = novoUuid();
        UUID osUrgente = novoUuid();

        admitir(osPadrao, 5).statusCode(201);
        admitir(osUrgente, 8).statusCode(201);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("prioridade", 9);
        body.put("observacao", "urgente");

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(body)
                .when().patch("/fila/{osUuid}/prioridade", osPadrao)
                .then().statusCode(200)
                .body("prioridade", equalTo(9))
                .body("posicao", equalTo(1));

        given().basePath(API)
                .when().get("/fila")
                .then().statusCode(200)
                .body("content[0].osUuid", equalTo(osPadrao.toString()));
    }

    @Test
    void deveAtribuirMecanico() {
        UUID osUuid = novoUuid();
        UUID mecanico = novoUuid();
        admitir(osUuid, 5).statusCode(201);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("mecanicoUuid", mecanico);

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(body)
                .when().patch("/fila/{osUuid}/mecanico", osUuid)
                .then().statusCode(200)
                .body("mecanicoUuid", equalTo(mecanico.toString()));

        given().basePath(API)
                .when().get("/fila/{osUuid}", osUuid)
                .then().statusCode(200)
                .body("mecanicoUuid", equalTo(mecanico.toString()));
    }

    @Test
    void deveRetornar404ParaItemInexistente() {
        given().basePath(API)
                .when().get("/fila/{osUuid}", novoUuid())
                .then().statusCode(404)
                .body("status", equalTo(404));
    }

    @Test
    void deveValidarPayloadDeAdmissao() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("osUuid", novoUuid());

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(body)
                .when().post("/fila")
                .then().statusCode(400);
    }

    @Test
    void deveRejeitarPrioridadeForaDaFaixaNoPatch() {
        UUID osUuid = novoUuid();
        admitir(osUuid, 5).statusCode(201);

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of("prioridade", 12))
                .when().patch("/fila/{osUuid}/prioridade", osUuid)
                .then().statusCode(400);
    }

    @Test
    void deveFiltrarFilaPorPrioridadeELimitarAFaixa() {
        UUID alta = novoUuid();
        UUID baixa = novoUuid();
        admitir(alta, 9).statusCode(201);
        admitir(baixa, 2).statusCode(201);

        given().basePath(API)
                .queryParam("prioridade", 2)
                .when().get("/fila")
                .then().statusCode(200)
                .body("totalElements", equalTo(1))
                .body("content[0].osUuid", equalTo(baixa.toString()))
                .body("content[0].posicao", equalTo(2));
    }

    @Test
    void deveRetornar404AoAlterarPrioridadeOuMecanicoDeOsForaDaFila() {
        UUID osUuid = novoUuid();
        admitir(osUuid, 5).statusCode(201);
        processarEvento.processar(new com.fiap.mekano.execution.domain.event.OsCanceladaEvento(
                UUID.randomUUID(), osUuid, "cliente desistiu", java.time.LocalDateTime.now()));

        given().basePath(API).contentType(ContentType.JSON)
                .body(Map.of("prioridade", 3))
                .when().patch("/fila/{osUuid}/prioridade", osUuid)
                .then().statusCode(404);
        given().basePath(API).contentType(ContentType.JSON)
                .body(Map.of("mecanicoUuid", novoUuid()))
                .when().patch("/fila/{osUuid}/mecanico", osUuid)
                .then().statusCode(404);
        given().basePath(API)
                .when().get("/fila/{osUuid}", osUuid)
                .then().statusCode(404);
        given().basePath(API)
                .when().get("/fila")
                .then().statusCode(200)
                .body("totalElements", equalTo(0));
    }
}
