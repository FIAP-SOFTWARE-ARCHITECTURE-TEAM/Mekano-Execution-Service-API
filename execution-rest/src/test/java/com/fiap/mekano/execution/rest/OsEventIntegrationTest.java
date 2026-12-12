package com.fiap.mekano.execution.rest;

import com.fiap.mekano.execution.domain.event.OrdemDeServicoCriadaEvento;
import com.fiap.mekano.execution.domain.event.OsCanceladaEvento;
import com.fiap.mekano.execution.domain.event.OsExecucaoIniciadaEvento;
import com.fiap.mekano.execution.domain.event.OsFinalizadaEvento;
import com.fiap.mekano.execution.domain.event.OsTransitionedEvento;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.port.in.ProcessarEventoOsUseCase;
import com.fiap.mekano.execution.domain.port.in.ResultadoProcessamento;
import com.fiap.mekano.execution.domain.port.out.ExecucaoRepositoryPort;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

/**
 * Testes de integração do consumer de eventos com idempotência real no banco.
 *
 * <p>Exercita o fluxo completo do OS: admissão, reconciliação de status, início do reparo,
 * finalização e cancelamento, garantindo que eventos duplicados não alterem o estado.</p>
 */
@QuarkusTest
class OsEventIntegrationTest extends IntegracaoTestBase {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 12, 10, 0);

    @Inject
    ProcessarEventoOsUseCase processarEvento;

    @Inject
    ExecucaoRepositoryPort execucaoRepository;

    @Test
    void deveAdmitirExatamenteUmaExecucaoPorOs() {
        UUID osUuid = novoUuid();
        OrdemDeServicoCriadaEvento evento = criada(UUID.randomUUID(), osUuid);

        assertThat(processarEvento.processar(evento)).isEqualTo(ResultadoProcessamento.PROCESSADO);

        assertThat(contar("execucoes")).isEqualTo(1);
        assertThat(contar("execucao_eventos")).isEqualTo(1);
        assertThat(contar("processed_events")).isEqualTo(1);

        given().basePath(API)
                .when().get("/execucoes/{osUuid}/status", osUuid)
                .then().statusCode(200)
                .body("status", equalTo("AGUARDANDO_DIAGNOSTICO"))
                .body("fase", equalTo("DIAGNOSTICO"));
    }

    @Test
    void naoDeveDuplicarNemRegredirComEventoRepetido() {
        UUID osUuid = novoUuid();
        UUID eventId = UUID.randomUUID();
        OrdemDeServicoCriadaEvento evento = criada(eventId, osUuid);

        assertThat(processarEvento.processar(evento)).isEqualTo(ResultadoProcessamento.PROCESSADO);
        assertThat(processarEvento.processar(evento)).isEqualTo(ResultadoProcessamento.DUPLICADO);

        assertThat(contar("execucoes")).isEqualTo(1);
        assertThat(contar("execucao_eventos")).isEqualTo(1);
        assertThat(contar("processed_events")).isEqualTo(1);

        given().basePath(API)
                .when().get("/execucoes/{osUuid}/status", osUuid)
                .then().statusCode(200)
                .body("status", equalTo("AGUARDANDO_DIAGNOSTICO"));
    }

    @Test
    void deveRefletirCancelamentoNoStatusERegistrarEvento() {
        UUID osUuid = novoUuid();
        processarEvento.processar(criada(UUID.randomUUID(), osUuid));

        ResultadoProcessamento resultado = processarEvento.processar(
                new OsCanceladaEvento(UUID.randomUUID(), osUuid, "Cliente desistiu", AGORA));

        assertThat(resultado).isEqualTo(ResultadoProcessamento.PROCESSADO);

        given().basePath(API)
                .when().get("/execucoes/{osUuid}/status", osUuid)
                .then().statusCode(200)
                .body("status", equalTo("CANCELADA"));

        assertThat(contar("execucao_eventos")).isEqualTo(2);
    }

    @Test
    void deveIgnorarCancelamentoDuplicado() {
        UUID osUuid = novoUuid();
        processarEvento.processar(criada(UUID.randomUUID(), osUuid));

        OsCanceladaEvento cancelamento = new OsCanceladaEvento(
                UUID.randomUUID(), osUuid, "Cliente desistiu", AGORA);
        assertThat(processarEvento.processar(cancelamento)).isEqualTo(ResultadoProcessamento.PROCESSADO);
        assertThat(processarEvento.processar(cancelamento)).isEqualTo(ResultadoProcessamento.DUPLICADO);

        assertThat(contar("execucao_eventos")).isEqualTo(2);
    }

    @Test
    void devePercorrerFluxoAteReparo() {
        UUID osUuid = novoUuid();
        UUID mecanico = novoUuid();

        processarEvento.processar(criada(UUID.randomUUID(), osUuid));
        assertThat(processarEvento.processar(transicao(osUuid, "RECEBIDA", "EM_DIAGNOSTICO")))
                .isEqualTo(ResultadoProcessamento.PROCESSADO);
        assertThat(processarEvento.processar(transicao(osUuid, "EM_DIAGNOSTICO", "AGUARDANDO_APROVACAO")))
                .isEqualTo(ResultadoProcessamento.PROCESSADO);
        assertThat(processarEvento.processar(transicao(osUuid, "AGUARDANDO_APROVACAO", "AGUARDANDO_REPARO")))
                .isEqualTo(ResultadoProcessamento.PROCESSADO);
        assertThat(processarEvento.processar(new OsExecucaoIniciadaEvento(
                UUID.randomUUID(), osUuid, mecanico, "início do reparo", AGORA)))
                .isEqualTo(ResultadoProcessamento.PROCESSADO);

        given().basePath(API)
                .when().get("/execucoes/{osUuid}/status", osUuid)
                .then().statusCode(200)
                .body("status", equalTo("EM_REPARO"))
                .body("fase", equalTo("REPARO"));

        given().basePath(API)
                .when().get("/execucoes/{osUuid}", osUuid)
                .then().statusCode(200)
                .body("mecanicoUuid", equalTo(mecanico.toString()))
                .body("reparoIniciadoEm", org.hamcrest.Matchers.notNullValue());
    }

    @Test
    void deveConfirmarFinalizacaoDeExecucaoJaSolicitada() {
        UUID osUuid = novoUuid();
        UUID mecanico = novoUuid();
        prepararExecucaoSolicitada(osUuid, mecanico);

        ResultadoProcessamento resultado = processarEvento.processar(new OsFinalizadaEvento(
                UUID.randomUUID(), osUuid, novoUuid(), novoUuid(), new BigDecimal("450.00"), AGORA));

        assertThat(resultado).isEqualTo(ResultadoProcessamento.PROCESSADO);

        given().basePath(API)
                .when().get("/execucoes/{osUuid}/status", osUuid)
                .then().statusCode(200)
                .body("status", equalTo("FINALIZADA"));

        given().basePath(API)
                .when().get("/execucoes/{osUuid}", osUuid)
                .then().statusCode(200)
                .body("mecanicoUuid", equalTo(mecanico.toString()))
                .body("finalizadaEm", org.hamcrest.Matchers.notNullValue());
    }

    @Test
    void deveIgnorarFinalizacaoSemSolicitacao() {
        UUID osUuid = novoUuid();
        processarEvento.processar(criada(UUID.randomUUID(), osUuid));

        ResultadoProcessamento resultado = processarEvento.processar(new OsFinalizadaEvento(
                UUID.randomUUID(), osUuid, novoUuid(), novoUuid(), new BigDecimal("450.00"), AGORA));

        assertThat(resultado).isEqualTo(ResultadoProcessamento.IGNORADO);

        given().basePath(API)
                .when().get("/execucoes/{osUuid}/status", osUuid)
                .then().statusCode(200)
                .body("status", equalTo("AGUARDANDO_DIAGNOSTICO"));
    }

    @Test
    void deveIgnorarTransicaoForaDeOrdem() {
        UUID osUuid = novoUuid();
        processarEvento.processar(criada(UUID.randomUUID(), osUuid));

        ResultadoProcessamento resultado = processarEvento.processar(
                transicao(osUuid, "RECEBIDA", "EM_REPARO"));

        assertThat(resultado).isEqualTo(ResultadoProcessamento.IGNORADO);
        assertThat(contar("execucao_eventos")).isEqualTo(1);

        given().basePath(API)
                .when().get("/execucoes/{osUuid}/status", osUuid)
                .then().statusCode(200)
                .body("status", equalTo("AGUARDANDO_DIAGNOSTICO"));
    }

    @Test
    void naoDeveRegredirEstadoTerminalComEventoAtrasado() {
        UUID osUuid = novoUuid();
        processarEvento.processar(criada(UUID.randomUUID(), osUuid));
        processarEvento.processar(new OsCanceladaEvento(
                UUID.randomUUID(), osUuid, "Cliente desistiu", AGORA));

        ResultadoProcessamento resultado = processarEvento.processar(
                transicao(osUuid, "RECEBIDA", "EM_DIAGNOSTICO"));

        assertThat(resultado).isEqualTo(ResultadoProcessamento.IGNORADO);

        given().basePath(API)
                .when().get("/execucoes/{osUuid}/status", osUuid)
                .then().statusCode(200)
                .body("status", equalTo("CANCELADA"));
    }

    private OrdemDeServicoCriadaEvento criada(UUID eventId, UUID osUuid) {
        return new OrdemDeServicoCriadaEvento(eventId, osUuid, novoUuid(), novoUuid(),
                "Ruído ao frear", AGORA);
    }

    /**
     * Semeia uma execução já em {@code FINALIZACAO_SOLICITADA} (estado produzido pelo comando
     * de finalização, disponível apenas na Sprint 3).
     */
    private void prepararExecucaoSolicitada(UUID osUuid, UUID mecanico) {
        Execucao execucao = Execucao.reconstitute(null, UUID.randomUUID(), osUuid, novoUuid(), novoUuid(),
                "Ruído ao frear", StatusExecucao.FINALIZACAO_SOLICITADA, FaseExecucao.ENCERRAMENTO,
                null, PrioridadeExecucao.padrao(), mecanico, null, null,
                AGORA, AGORA, AGORA, AGORA, AGORA, null, null, null, 0L);
        QuarkusTransaction.requiringNew().run(() -> execucaoRepository.salvar(execucao));
    }

    private OsTransitionedEvento transicao(UUID osUuid, String anterior, String novo) {
        return new OsTransitionedEvento(UUID.randomUUID(), osUuid, anterior, novo, null, AGORA);
    }
}
