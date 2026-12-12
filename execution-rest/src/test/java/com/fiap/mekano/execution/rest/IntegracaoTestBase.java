package com.fiap.mekano.execution.rest;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;

/**
 * Base dos testes de integração REST com H2 em modo PostgreSQL.
 */
@QuarkusTest
public abstract class IntegracaoTestBase {

    /** Prefixo REST da aplicação. */
    protected static final String API = "/api/v1";

    @Inject
    EntityManager entityManager;

    /**
     * Limpa as tabelas antes de cada teste para garantir isolamento.
     */
    @BeforeEach
    void limparBanco() {
        QuarkusTransaction.requiringNew().run(() -> {
            entityManager.createNativeQuery("delete from execucao_eventos").executeUpdate();
            entityManager.createNativeQuery("delete from processed_events").executeUpdate();
            entityManager.createNativeQuery("delete from outbox_events").executeUpdate();
            entityManager.createNativeQuery("delete from execucoes").executeUpdate();
        });
    }

    /**
     * Cria um UUID de OS aleatório.
     *
     * @return UUID novo
     */
    protected UUID novoUuid() {
        return UUID.randomUUID();
    }

    /**
     * Admite uma OS pela API.
     *
     * @param osUuid     identificador da OS
     * @param prioridade prioridade (pode ser nula)
     * @return resposta validável
     */
    protected ValidatableResponse admitir(UUID osUuid, Integer prioridade) {
        return admitir(osUuid, novoUuid(), novoUuid(), "Ruído ao frear", prioridade);
    }

    /**
     * Admite uma OS pela API com payload completo (permite repetir exatamente os mesmos dados).
     *
     * @param osUuid            identificador da OS
     * @param clienteUuid       identificador do cliente
     * @param veiculoUuid       identificador do veículo
     * @param descricaoProblema descrição do problema
     * @param prioridade        prioridade (pode ser nula)
     * @return resposta validável
     */
    protected ValidatableResponse admitir(UUID osUuid,
                                          UUID clienteUuid,
                                          UUID veiculoUuid,
                                          String descricaoProblema,
                                          Integer prioridade) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("osUuid", osUuid);
        body.put("clienteUuid", clienteUuid);
        body.put("veiculoUuid", veiculoUuid);
        body.put("descricaoProblema", descricaoProblema);
        if (prioridade != null) {
            body.put("prioridade", prioridade);
        }
        return given()
                .basePath(API)
                .contentType(ContentType.JSON)
                .body(body)
                .when()
                .post("/fila")
                .then();
    }

    /**
     * Conta registros de uma tabela.
     *
     * @param tabela nome da tabela
     * @return quantidade de linhas
     */
    protected long contar(String tabela) {
        return QuarkusTransaction.requiringNew().call(() ->
                ((Number) entityManager.createNativeQuery("select count(*) from " + tabela)
                        .getSingleResult()).longValue());
    }
}
