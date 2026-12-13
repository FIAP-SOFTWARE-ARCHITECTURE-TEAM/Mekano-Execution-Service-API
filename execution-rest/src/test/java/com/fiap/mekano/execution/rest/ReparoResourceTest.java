package com.fiap.mekano.execution.rest;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.OutboxEvent;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.port.out.ExecucaoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.OsClientPort;
import com.fiap.mekano.execution.domain.port.out.OutboxEventPort;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;
import com.fiap.mekano.execution.domain.valueobject.StatusOs;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Testes de integração dos comandos de reparo, pausa, retomada e finalização assíncrona.
 */
@QuarkusTest
class ReparoResourceTest extends IntegracaoTestBase {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 12, 18, 0);

    @InjectMock
    OsClientPort osClientPort;

    @Inject
    ExecucaoRepositoryPort execucaoRepository;

    @Inject
    OutboxEventPort outboxEventPort;

    @Test
    void deveIniciarReparoEPausarERetomarSemChamarOsNovamente() {
        UUID osUuid = prepararAguardandoReparo();
        UUID mecanico = novoUuid();

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of("mecanicoUuid", mecanico, "observacao", "Início do reparo"))
                .when().post("/execucoes/{osUuid}/iniciar-reparo", osUuid)
                .then().statusCode(200)
                .body("status", equalTo("EM_REPARO"))
                .body("fase", equalTo("REPARO"))
                .body("mecanicoUuid", equalTo(mecanico.toString()))
                .body("reparoIniciadoEm", notNullValue());

        verify(osClientPort).iniciarExecucao(osUuid, mecanico, "Início do reparo");

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of("motivo", "Aguardando peça"))
                .when().post("/execucoes/{osUuid}/pausar", osUuid)
                .then().statusCode(200)
                .body("status", equalTo("PAUSADA"))
                .body("ultimaObservacao", equalTo("Aguardando peça"));

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of("observacao", "Peça recebida"))
                .when().post("/execucoes/{osUuid}/retomar", osUuid)
                .then().statusCode(200)
                .body("status", equalTo("EM_REPARO"))
                .body("ultimaObservacao", equalTo("Peça recebida"));

        verify(osClientPort, times(1)).iniciarExecucao(any(), any(), any());
        verify(osClientPort, never()).consultarStatus(any());
    }

    @Test
    void deveExigirMecanicoAoIniciarReparo() {
        UUID osUuid = prepararAguardandoReparo();

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of("observacao", "sem mecânico"))
                .when().post("/execucoes/{osUuid}/iniciar-reparo", osUuid)
                .then().statusCode(400)
                .body("status", equalTo(400));

        verify(osClientPort, never()).iniciarExecucao(any(), any(), any());
    }

    @Test
    void deveReconciliar422DoOsAoIniciarReparo() {
        UUID osUuid = prepararAguardandoReparo();
        UUID mecanico = novoUuid();
        doThrow(AppException.transicaoInvalida("recusado"))
                .when(osClientPort).iniciarExecucao(osUuid, mecanico, null);
        when(osClientPort.consultarStatus(osUuid)).thenReturn(new StatusOs(osUuid, "EM_EXECUCAO"));

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of("mecanicoUuid", mecanico))
                .when().post("/execucoes/{osUuid}/iniciar-reparo", osUuid)
                .then().statusCode(200)
                .body("status", equalTo("EM_REPARO"));

        verify(osClientPort).consultarStatus(osUuid);
    }

    @Test
    void deveRejeitarPausaSemMotivo() {
        UUID osUuid = prepararEmReparo();

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of("motivo", " "))
                .when().post("/execucoes/{osUuid}/pausar", osUuid)
                .then().statusCode(400);
    }

    @Test
    void deveFinalizarAssincronamenteGravandoOutbox() {
        UUID osUuid = prepararEmReparo();

        String eventId = given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of("observacao", "Serviço concluído"))
                .when().post("/execucoes/{osUuid}/finalizar", osUuid)
                .then().statusCode(202)
                .body("status", equalTo("FINALIZACAO_SOLICITADA"))
                .body("osUuid", equalTo(osUuid.toString()))
                .body("eventId", notNullValue())
                .body("mensagem", equalTo("Finalização enviada ao OS Service"))
                .body("finalizacaoSolicitadaEm", notNullValue())
                .extract().path("eventId");

        assertThat(contar("outbox_events")).isEqualTo(1);
        String payload = payloadOutbox();
        assertThat(payload)
                .contains("\"eventId\":\"" + eventId + "\"")
                .contains("\"osUuid\":\"" + osUuid + "\"")
                .contains("\"eventType\":\"ExecucaoFinalizada\"")
                .contains("\"version\":\"1.0\"")
                .contains("\"observacao\":\"Serviço concluído\"");

        given().basePath(API)
                .when().get("/execucoes/{osUuid}/historico", osUuid)
                .then().statusCode(200)
                .body("content.tipoEvento", containsInAnyOrder(
                        "EXECUCAO_ADMITIDA", "DIAGNOSTICO_INICIADO", "DIAGNOSTICO_FINALIZADO",
                        "ESTADO_RECONCILIADO", "REPARO_INICIADO", "FINALIZACAO_SOLICITADA"));
    }

    @Test
    void naoDeveFinalizarDuasVezes() {
        UUID osUuid = prepararEmReparo();
        finalizar(osUuid, "primeira").statusCode(202);

        finalizar(osUuid, "segunda").statusCode(422);

        assertThat(contar("outbox_events")).isEqualTo(1);
    }

    @Test
    void deveReprocessarFinalizacaoReutilizandoEventoExistente() {
        UUID osUuid = novoUuid();
        UUID eventId = novoUuid();
        semearExecucao(osUuid, StatusExecucao.FALHA_FINALIZACAO);
        QuarkusTransaction.requiringNew().run(() -> outboxEventPort.salvar(
                OutboxEvent.pendente(eventId, osUuid, "ExecucaoFinalizada", "{}", AGORA)));

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of("observacao", "retry"))
                .when().post("/execucoes/{osUuid}/reprocessar-finalizacao", osUuid)
                .then().statusCode(202)
                .body("status", equalTo("FINALIZACAO_SOLICITADA"))
                .body("eventId", equalTo(eventId.toString()));

        assertThat(contar("outbox_events")).isEqualTo(1);
        int attempts = QuarkusTransaction.requiringNew().call(() -> ((Number) entityManager
                .createNativeQuery("select attempts from outbox_events").getSingleResult()).intValue());
        assertThat(attempts).isZero();
    }

    @Test
    void deveCriarEventoAoReprocessarSemOutboxAnterior() {
        UUID osUuid = novoUuid();
        semearExecucao(osUuid, StatusExecucao.FALHA_FINALIZACAO);

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of())
                .when().post("/execucoes/{osUuid}/reprocessar-finalizacao", osUuid)
                .then().statusCode(202)
                .body("eventId", notNullValue())
                .body("status", equalTo("FINALIZACAO_SOLICITADA"));

        assertThat(contar("outbox_events")).isEqualTo(1);
    }

    @Test
    void naoDeveReprocessarForaDeFalha() {
        UUID osUuid = prepararEmReparo();

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of())
                .when().post("/execucoes/{osUuid}/reprocessar-finalizacao", osUuid)
                .then().statusCode(422);
    }

    private io.restassured.response.ValidatableResponse finalizar(UUID osUuid, String observacao) {
        return given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of("observacao", observacao))
                .when().post("/execucoes/{osUuid}/finalizar", osUuid)
                .then();
    }

    private UUID prepararAguardandoReparo() {
        UUID osUuid = novoUuid();
        admitir(osUuid, 5).statusCode(201);
        given().basePath(API).contentType(ContentType.JSON).body(Map.of())
                .when().post("/execucoes/{osUuid}/iniciar-diagnostico", osUuid)
                .then().statusCode(200);
        given().basePath(API).contentType(ContentType.JSON)
                .body(Map.of("descricao", "Pastilhas gastas"))
                .when().post("/execucoes/{osUuid}/finalizar-diagnostico", osUuid)
                .then().statusCode(200);
        given().basePath(API).contentType(ContentType.JSON).body(Map.of())
                .when().post("/execucoes/{osUuid}/simular-aprovacao", osUuid)
                .then().statusCode(200);
        return osUuid;
    }

    private UUID prepararEmReparo() {
        UUID osUuid = prepararAguardandoReparo();
        given().basePath(API).contentType(ContentType.JSON)
                .body(Map.of("mecanicoUuid", novoUuid()))
                .when().post("/execucoes/{osUuid}/iniciar-reparo", osUuid)
                .then().statusCode(200);
        return osUuid;
    }

    private void semearExecucao(UUID osUuid, StatusExecucao status) {
        LocalDateTime solicitadaEm = status == StatusExecucao.FALHA_FINALIZACAO ? AGORA : null;
        Execucao execucao = Execucao.reconstitute(null, novoUuid(), osUuid, novoUuid(), novoUuid(),
                "Ruído ao frear", status, FaseExecucao.ENCERRAMENTO, null,
                PrioridadeExecucao.padrao(), novoUuid(), null, null, AGORA, AGORA, AGORA,
                AGORA, solicitadaEm, null, null, null, 0L);
        QuarkusTransaction.requiringNew().run(() -> execucaoRepository.salvar(execucao));
    }

    private String payloadOutbox() {
        return QuarkusTransaction.requiringNew().call(() -> (String) entityManager
                .createNativeQuery("select payload from outbox_events").getSingleResult());
    }
}
