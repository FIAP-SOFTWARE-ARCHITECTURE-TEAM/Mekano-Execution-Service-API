package com.fiap.mekano.execution.rest;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.OutboxEvent;
import com.fiap.mekano.execution.domain.port.out.MudancaExecucao;
import com.fiap.mekano.execution.domain.port.out.PersistenciaTransacionalPort;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;

/**
 * Base dos testes de integração REST com DynamoDB Local em processo.
 */
@QuarkusTest
@QuarkusTestResource(DynamoLocalResource.class)
public abstract class IntegracaoTestBase {

    /** Prefixo REST da aplicação. */
    protected static final String API = "/api/v1";

    @Inject
    protected DynamoDbClient dynamo;

    @Inject
    protected PersistenciaTransacionalPort persistencia;

    /**
     * Limpa as tabelas antes de cada teste para garantir isolamento.
     */
    @BeforeEach
    void limparBanco() {
        limpar("execucoes", "OS_UUID", null);
        limpar("execucao_eventos", "OS_UUID", "OCORRIDO_EM_SEQ");
        limpar("processed_events", "EVENTO_ID", null);
        limpar("outbox_events", "EVENT_ID", null);
    }

    private void limpar(String tabela, String pk, String sk) {
        for (Map<String, AttributeValue> item : dynamo.scan(ScanRequest.builder().tableName(tabela).build()).items()) {
            Map<String, AttributeValue> chave = sk == null
                    ? Map.of(pk, item.get(pk))
                    : Map.of(pk, item.get(pk), sk, item.get(sk));
            dynamo.deleteItem(b -> b.tableName(tabela).key(chave));
        }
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
     * Semeia uma execução já formada (estado arbitrário) direto na persistência.
     *
     * @param execucao execução a gravar
     */
    protected void semear(Execucao execucao) {
        persistencia.gravar(MudancaExecucao.comando(execucao, List.of(), List.of(),
                java.time.LocalDateTime.of(2026, 12, 12, 18, 0)));
    }

    /**
     * Semeia um evento no outbox.
     *
     * @param evento evento do outbox
     */
    protected void semearOutbox(OutboxEvent evento) {
        persistencia.gravar(new MudancaExecucao(null, List.of(), List.of(evento), null,
                java.time.LocalDateTime.of(2026, 12, 12, 18, 0)));
    }

    /**
     * Conta registros de uma tabela.
     *
     * @param tabela nome da tabela
     * @return quantidade de itens
     */
    protected long contar(String tabela) {
        return dynamo.scan(ScanRequest.builder().tableName(tabela).build()).count();
    }

    /**
     * Itens de uma tabela.
     *
     * @param tabela nome da tabela
     * @return itens lidos por scan
     */
    protected List<Map<String, AttributeValue>> itens(String tabela) {
        return dynamo.scan(ScanRequest.builder().tableName(tabela).build()).items();
    }

    /**
     * Lê um atributo textual da execução da OS.
     *
     * @param osUuid   OS
     * @param atributo nome do atributo
     * @return valor ou nulo
     */
    protected String atributoDaExecucao(UUID osUuid, String atributo) {
        AttributeValue valor = dynamo.getItem(GetItemRequest.builder().tableName("execucoes")
                .key(Map.of("OS_UUID", AttributeValue.builder().s(osUuid.toString()).build()))
                .consistentRead(true).build()).item().get(atributo);
        return valor == null ? null : valor.s() != null ? valor.s() : valor.n();
    }
}
