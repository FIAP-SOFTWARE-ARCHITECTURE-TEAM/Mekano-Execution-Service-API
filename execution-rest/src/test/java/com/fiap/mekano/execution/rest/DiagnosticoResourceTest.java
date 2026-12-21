package com.fiap.mekano.execution.rest;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.model.TipoEventoExecucao;
import com.fiap.mekano.execution.domain.port.out.ExecucaoEventoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.OsClientPort;
import com.fiap.mekano.execution.domain.valueobject.StatusOs;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Testes de integração dos comandos de diagnóstico, com o OS Service mockado.
 */
@QuarkusTest
@TestSecurity(user = "teste", roles = {"recepcionista", "mecanico", "administrador"})
class DiagnosticoResourceTest extends IntegracaoTestBase {

    private static final UUID REFERENCIA = UUID.fromString("55555555-5555-5555-5555-555555555555");

    @InjectMock
    OsClientPort osClientPort;

    @Inject
    ExecucaoEventoRepositoryPort eventoRepository;

    @Test
    void deveIniciarDiagnosticoChamandoOs() {
        UUID osUuid = novoUuid();
        UUID mecanico = novoUuid();
        admitir(osUuid, 5).statusCode(201);

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of("mecanicoUuid", mecanico, "observacao", "Início do diagnóstico"))
                .when().post("/execucoes/{osUuid}/iniciar-diagnostico", osUuid)
                .then().statusCode(200)
                .body("status", equalTo("EM_DIAGNOSTICO"))
                .body("mecanicoUuid", equalTo(mecanico.toString()))
                .body("diagnosticoIniciadoEm", notNullValue());

        verify(osClientPort).iniciarDiagnostico(osUuid);

        given().basePath(API)
                .when().get("/execucoes/{osUuid}/historico", osUuid)
                .then().statusCode(200)
                .body("totalElements", equalTo(2))
                .body("content.tipoEvento", containsInAnyOrder("EXECUCAO_ADMITIDA", "DIAGNOSTICO_INICIADO"));
    }

    @Test
    void deveConsiderarIdempotenteQuandoOsRetorna409() {
        UUID osUuid = novoUuid();
        admitir(osUuid, 5).statusCode(201);
        doThrow(AppException.transicaoInvalida("recusado"))
                .when(osClientPort).iniciarDiagnostico(osUuid);
        when(osClientPort.consultarStatus(osUuid)).thenReturn(new StatusOs(osUuid, "EM_DIAGNOSTICO"));

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of())
                .when().post("/execucoes/{osUuid}/iniciar-diagnostico", osUuid)
                .then().statusCode(200)
                .body("status", equalTo("EM_DIAGNOSTICO"));

        verify(osClientPort).consultarStatus(osUuid);
    }

    @Test
    void deveRetornar503QuandoOsIndisponivelSemAlterarEstado() {
        UUID osUuid = novoUuid();
        admitir(osUuid, 5).statusCode(201);
        doThrow(AppException.indisponivel("fora do ar"))
                .when(osClientPort).iniciarDiagnostico(osUuid);

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of())
                .when().post("/execucoes/{osUuid}/iniciar-diagnostico", osUuid)
                .then().statusCode(503)
                .body("status", equalTo(503));

        given().basePath(API)
                .when().get("/execucoes/{osUuid}", osUuid)
                .then().statusCode(200)
                .body("status", equalTo("AGUARDANDO_DIAGNOSTICO"));

        given().basePath(API)
                .when().get("/execucoes/{osUuid}/historico", osUuid)
                .then().statusCode(200)
                .body("totalElements", equalTo(1));
    }

    @Test
    void deveRejeitarFinalizacaoForaDeEmDiagnostico() {
        UUID osUuid = novoUuid();
        admitir(osUuid, 5).statusCode(201);

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of("descricao", "Pastilhas gastas"))
                .when().post("/execucoes/{osUuid}/finalizar-diagnostico", osUuid)
                .then().statusCode(409);

        verifyNoInteractions(osClientPort);
    }

    @Test
    void deveFinalizarDiagnosticoEPersistirHistorico() {
        UUID osUuid = novoUuid();
        admitir(osUuid, 5).statusCode(201);
        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of())
                .when().post("/execucoes/{osUuid}/iniciar-diagnostico", osUuid)
                .then().statusCode(200);

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "descricao", "Pastilhas de freio gastas",
                        "itens", List.of(Map.of(
                                "referenciaUuid", REFERENCIA,
                                "tipo", "PECA",
                                "quantidade", 4)),
                        "observacao", "Fim do diagnóstico"))
                .when().post("/execucoes/{osUuid}/finalizar-diagnostico", osUuid)
                .then().statusCode(200)
                .body("status", equalTo("AGUARDANDO_APROVACAO"))
                .body("diagnosticoFinalizadoEm", notNullValue());

        verify(osClientPort).finalizarDiagnostico(eq(osUuid), eq("Pastilhas de freio gastas"), anyList());

        given().basePath(API)
                .when().get("/execucoes/{osUuid}/historico", osUuid)
                .then().statusCode(200)
                .body("totalElements", equalTo(3))
                .body("content.tipoEvento", containsInAnyOrder(
                        "EXECUCAO_ADMITIDA", "DIAGNOSTICO_INICIADO", "DIAGNOSTICO_FINALIZADO"));

        String payload = eventoRepository.listarPorOsUuid(osUuid, 0, 20).content().stream()
                .filter(evento -> evento.getTipoEvento() == TipoEventoExecucao.DIAGNOSTICO_FINALIZADO)
                .findFirst()
                .orElseThrow()
                .getPayload();
        assertThat(payload)
                .contains("Pastilhas de freio gastas", REFERENCIA.toString(), "\"quantidade\":4");
    }

    @Test
    void deveValidarDescricaoObrigatoriaAoFinalizar() {
        UUID osUuid = novoUuid();
        admitir(osUuid, 5).statusCode(201);

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of("itens", List.of()))
                .when().post("/execucoes/{osUuid}/finalizar-diagnostico", osUuid)
                .then().statusCode(400)
                .body("status", equalTo(400));

        verifyNoInteractions(osClientPort);
    }

    @Test
    void deveSimularAprovacaoAposFinalizarDiagnostico() {
        UUID osUuid = novoUuid();
        admitir(osUuid, 5).statusCode(201);
        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of())
                .when().post("/execucoes/{osUuid}/iniciar-diagnostico", osUuid)
                .then().statusCode(200);
        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of("descricao", "Revisão concluída"))
                .when().post("/execucoes/{osUuid}/finalizar-diagnostico", osUuid)
                .then().statusCode(200);

        given().basePath(API)
                .contentType(ContentType.JSON)
                .body(Map.of("observacao", "Aprovação simulada"))
                .when().post("/execucoes/{osUuid}/simular-aprovacao", osUuid)
                .then().statusCode(200)
                .body("status", equalTo("AGUARDANDO_REPARO"));
    }
}
