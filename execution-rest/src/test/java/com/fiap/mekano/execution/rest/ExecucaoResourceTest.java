package com.fiap.mekano.execution.rest;

import io.restassured.http.ContentType;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;

@QuarkusTest
@TestSecurity(user = "teste", roles = {"recepcionista", "mecanico", "administrador"})
class ExecucaoResourceTest extends IntegracaoTestBase {

    @Test
    void deveConsultarDetalheStatusEHistorico() {
        UUID osUuid = novoUuid();
        admitir(osUuid, 2).statusCode(201);

        given().basePath(API)
                .when().get("/execucoes/{osUuid}", osUuid)
                .then().statusCode(200)
                .body("osUuid", equalTo(osUuid.toString()))
                .body("status", equalTo("AGUARDANDO_DIAGNOSTICO"))
                .body("fase", equalTo("DIAGNOSTICO"))
                .body("prioridade", equalTo(2))
                .body("execucaoUuid", notNullValue());

        given().basePath(API)
                .when().get("/execucoes/{osUuid}/status", osUuid)
                .then().statusCode(200)
                .body("osUuid", equalTo(osUuid.toString()))
                .body("status", equalTo("AGUARDANDO_DIAGNOSTICO"))
                .body("fase", equalTo("DIAGNOSTICO"))
                .body("atualizadoEm", notNullValue());

        given().basePath(API)
                .when().get("/execucoes/{osUuid}/historico", osUuid)
                .then().statusCode(200)
                .body("totalElements", equalTo(1))
                .body("content[0].tipoEvento", equalTo("EXECUCAO_ADMITIDA"))
                .body("content[0].origem", equalTo("COMANDO_API"));
    }

    @Test
    void deveListarExecucoesComPaginacao() {
        admitir(novoUuid(), 5).statusCode(201);
        admitir(novoUuid(), 5).statusCode(201);

        given().basePath(API)
                .when().get("/execucoes")
                .then().statusCode(200)
                .body("totalElements", equalTo(2))
                .body("size", equalTo(20))
                .body("content", hasSize(2));

        given().basePath(API)
                .queryParam("page", 0)
                .queryParam("size", 1)
                .when().get("/execucoes")
                .then().statusCode(200)
                .body("totalElements", equalTo(2))
                .body("content", hasSize(1))
                .body("totalPages", equalTo(2));
    }

    @Test
    void deveRegistrarHistoricoDePrioridadeEMecanico() {
        UUID osUuid = novoUuid();
        UUID mecanico = novoUuid();
        admitir(osUuid, 5).statusCode(201);

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of("prioridade", 1))
                .when().patch("/fila/{osUuid}/prioridade", osUuid)
                .then().statusCode(200);

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of("mecanicoUuid", mecanico))
                .when().patch("/fila/{osUuid}/mecanico", osUuid)
                .then().statusCode(200);

        given().basePath(API)
                .when().get("/execucoes/{osUuid}/historico", osUuid)
                .then().statusCode(200)
                .body("totalElements", equalTo(3))
                .body("content.tipoEvento", containsInAnyOrder(
                        "EXECUCAO_ADMITIDA", "PRIORIDADE_ALTERADA", "MECANICO_ATRIBUIDO"));
    }

    @Test
    void deveRetornar404ParaExecucaoInexistente() {
        given().basePath(API)
                .when().get("/execucoes/{osUuid}", novoUuid())
                .then().statusCode(404)
                .body("status", equalTo(404));

        given().basePath(API)
                .when().get("/execucoes/{osUuid}/historico", novoUuid())
                .then().statusCode(404);

        given().basePath(API)
                .when().get("/execucoes/{osUuid}/status", novoUuid())
                .then().statusCode(404);
    }
}
