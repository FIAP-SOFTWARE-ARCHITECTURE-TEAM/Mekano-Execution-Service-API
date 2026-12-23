package com.fiap.mekano.execution.infrastructure.dynamo;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.OrigemEvento;
import com.fiap.mekano.execution.domain.model.OutboxEvent;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.model.StatusOutboxEvent;
import com.fiap.mekano.execution.domain.port.in.query.FiltroExecucao;
import com.fiap.mekano.execution.domain.port.in.query.FiltroFila;
import com.fiap.mekano.execution.domain.port.out.MudancaExecucao;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.model.DescribeTableRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Adapters DynamoDB contra o DynamoDB Local: fila (gsi_fila), transação, versão e outbox. */
class DynamoAdaptersTest {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 12, 8, 0);
    private static final FiltroFila TUDO = new FiltroFila(null, null, null, null, 0, 100);

    private static DynamoLocalSupport dynamo;

    private DynamoExecucaoRepository execucoes;
    private DynamoExecucaoEventoRepository historico;
    private DynamoOutboxRepository outbox;
    private DynamoProcessedEventRepository processados;
    private DynamoPersistenciaAdapter persistencia;

    @BeforeAll
    static void iniciar() throws Exception {
        dynamo = new DynamoLocalSupport();
    }

    @AfterAll
    static void encerrar() throws Exception {
        dynamo.close();
    }

    @BeforeEach
    void setUp() {
        limpar(dynamo.tabelas.execucoes(), "OS_UUID", null);
        limpar(dynamo.tabelas.execucaoEventos(), "OS_UUID", "OCORRIDO_EM_SEQ");
        limpar(dynamo.tabelas.outboxEvents(), "EVENT_ID", null);
        limpar(dynamo.tabelas.processedEvents(), "EVENTO_ID", null);
        execucoes = new DynamoExecucaoRepository(dynamo.client, dynamo.tabelas);
        historico = new DynamoExecucaoEventoRepository(dynamo.client, dynamo.tabelas);
        outbox = new DynamoOutboxRepository(dynamo.client, dynamo.tabelas, 7);
        processados = new DynamoProcessedEventRepository(dynamo.client, dynamo.tabelas);
        persistencia = new DynamoPersistenciaAdapter(dynamo.client, dynamo.tabelas, 30);
    }

    private void limpar(String tabela, String pk, String sk) {
        for (Map<String, software.amazon.awssdk.services.dynamodb.model.AttributeValue> item
                : dynamo.client.scan(ScanRequest.builder().tableName(tabela).build()).items()) {
            Map<String, software.amazon.awssdk.services.dynamodb.model.AttributeValue> chave =
                    sk == null ? Map.of(pk, item.get(pk)) : Map.of(pk, item.get(pk), sk, item.get(sk));
            dynamo.client.deleteItem(b -> b.tableName(tabela).key(chave));
        }
    }

    private Execucao execucao(StatusExecucao status, int prioridade, LocalDateTime entrouEm) {
        UUID os = UUID.randomUUID();
        return Execucao.reconstitute(UUID.randomUUID(), os, UUID.randomUUID(), UUID.randomUUID(), "problema",
                status, status == StatusExecucao.PAUSADA ? FaseExecucao.REPARO : status.fasePadrao(), null,
                PrioridadeExecucao.de(prioridade), null, null, null,
                entrouEm, null, null, null, null, null, null, null, entrouEm, status.filaStatus() != null,
                null, null);
    }

    private void gravar(Execucao e) {
        persistencia.gravar(MudancaExecucao.comando(e, List.of(), List.of(), T0));
    }

    private List<UUID> fila(FiltroFila filtro) {
        return execucoes.listarFila(filtro).stream().map(Execucao::getOsUuid).toList();
    }

    @Test
    void deveCriarAsQuatroTabelasComIndices() {
        var execucoesTabela = dynamo.client.describeTable(DescribeTableRequest.builder()
                .tableName("execucoes").build()).table();
        assertThat(execucoesTabela.globalSecondaryIndexes()).extracting("indexName")
                .containsExactlyInAnyOrder("gsi_fila", "gsi_status", "gsi_mecanico");
        assertThat(dynamo.client.describeTable(b -> b.tableName("outbox_events")).table()
                .globalSecondaryIndexes()).extracting("indexName").containsExactly("gsi_pendentes");
        assertThat(dynamo.client.describeTable(b -> b.tableName("execucao_eventos")).table().keySchema()).hasSize(2);
        assertThat(dynamo.client.describeTable(b -> b.tableName("processed_events")).table().keySchema()).hasSize(1);
    }

    @Test
    void deveGravarELerExecucaoPreservandoOsCampos() {
        Execucao e = execucao(StatusExecucao.AGUARDANDO_REPARO, 8, T0);
        e.atribuirMecanico(UUID.randomUUID(), "m", T0);
        gravar(e);

        Execucao lida = execucoes.buscarPorOsUuid(e.getOsUuid()).orElseThrow();

        assertThat(lida.getStatus()).isEqualTo(StatusExecucao.AGUARDANDO_REPARO);
        assertThat(lida.getFase()).isEqualTo(FaseExecucao.REPARO);
        assertThat(lida.getPrioridade().getValor()).isEqualTo(8);
        assertThat(lida.getMecanicoUuid()).isEqualTo(e.getMecanicoUuid());
        assertThat(lida.getEntrouEm()).isEqualTo(T0);
        assertThat(lida.getVersion()).isZero();
        assertThat(lida.estaNaFila()).isTrue();
        assertThat(execucoes.buscarPorOsUuid(UUID.randomUUID())).isEmpty();
    }

    @Test
    void deveManterIndiceDaFilaEsparsoSemAtributosForaDaFila() {
        Execucao finalizada = execucao(StatusExecucao.FINALIZADA, 5, T0);
        gravar(finalizada);

        var item = dynamo.client.getItem(GetItemRequest.builder().tableName("execucoes")
                .key(Map.of("OS_UUID", Attr.s(finalizada.getOsUuid().toString()))).build()).item();

        assertThat(item).doesNotContainKeys("FILA_STATUS", "FILA_ORDEM");
        assertThat(fila(TUDO)).isEmpty();
    }

    @Test
    void deveLerAFilaPorStatusPrioridadeNoveNaFrenteEMaisAntigaPrimeiro() {
        Execucao recebida = execucao(StatusExecucao.AGUARDANDO_DIAGNOSTICO, 9, T0);
        Execucao diagnostico = execucao(StatusExecucao.EM_DIAGNOSTICO, 0, T0);
        Execucao aprovacao = execucao(StatusExecucao.AGUARDANDO_APROVACAO, 5, T0);
        Execucao p5Antiga = execucao(StatusExecucao.AGUARDANDO_REPARO, 5, T0);
        Execucao p9 = execucao(StatusExecucao.AGUARDANDO_REPARO, 9, T0.plusHours(3));
        Execucao p5Nova = execucao(StatusExecucao.AGUARDANDO_REPARO, 5, T0.plusHours(1));
        Execucao emReparo = execucao(StatusExecucao.EM_REPARO, 1, T0.plusHours(9));
        Execucao pausada = execucao(StatusExecucao.PAUSADA, 9, T0.plusHours(9));
        for (Execucao e : List.of(recebida, diagnostico, aprovacao, p5Antiga, p9, p5Nova, emReparo, pausada)) {
            gravar(e);
        }
        gravar(execucao(StatusExecucao.FINALIZADA, 9, T0));
        gravar(execucao(StatusExecucao.CANCELADA, 9, T0));
        gravar(execucao(StatusExecucao.FINALIZACAO_SOLICITADA, 9, T0));
        gravar(execucao(StatusExecucao.FALHA_FINALIZACAO, 9, T0));

        assertThat(fila(TUDO)).containsExactly(
                pausada.getOsUuid(), emReparo.getOsUuid(),
                p9.getOsUuid(), p5Antiga.getOsUuid(), p5Nova.getOsUuid(),
                aprovacao.getOsUuid(), diagnostico.getOsUuid(), recebida.getOsUuid());
    }

    @Test
    void deveFiltrarFilaPorPrioridadePorChaveDeOrdenacao() {
        Execucao p9 = execucao(StatusExecucao.AGUARDANDO_REPARO, 9, T0);
        Execucao p5 = execucao(StatusExecucao.AGUARDANDO_REPARO, 5, T0);
        gravar(p9);
        gravar(p5);

        assertThat(fila(new FiltroFila(null, null, null, 5, 0, 10))).containsExactly(p5.getOsUuid());
        assertThat(fila(new FiltroFila(null, StatusExecucao.AGUARDANDO_REPARO, null, null, 0, 10)))
                .containsExactly(p9.getOsUuid(), p5.getOsUuid());
    }

    @Test
    void deveRemoverDaFilaERecriarComNovaOrdem() {
        Execucao a = execucao(StatusExecucao.AGUARDANDO_REPARO, 5, T0);
        Execucao b = execucao(StatusExecucao.AGUARDANDO_REPARO, 5, T0.plusHours(1));
        gravar(a);
        gravar(b);

        Execucao carregada = execucoes.buscarPorOsUuid(a.getOsUuid()).orElseThrow();
        carregada.retirarDaFilaPorRecusaDeReserva(OrigemEvento.RECONCILIACAO, null, T0.plusHours(2));
        gravar(carregada);
        assertThat(fila(TUDO)).containsExactly(b.getOsUuid());

        carregada.aplicarStatus(StatusExecucao.AGUARDANDO_REPARO, OrigemEvento.RECONCILIACAO, null, T0.plusHours(3));
        gravar(carregada);

        assertThat(fila(TUDO)).containsExactly(b.getOsUuid(), a.getOsUuid());
        assertThat(execucoes.buscarPorOsUuid(a.getOsUuid()).orElseThrow().getEntrouEm()).isEqualTo(T0.plusHours(3));
    }

    @Test
    void deveListarPorStatusEMecanicoEPaginar() {
        UUID mecanico = UUID.randomUUID();
        Execucao a = execucao(StatusExecucao.EM_REPARO, 5, T0);
        a.atribuirMecanico(mecanico, null, T0);
        Execucao b = execucao(StatusExecucao.EM_REPARO, 5, T0.plusHours(1));
        Execucao c = execucao(StatusExecucao.FINALIZADA, 5, T0.plusHours(2));
        gravar(a);
        gravar(b);
        gravar(c);

        assertThat(execucoes.listar(new FiltroExecucao(StatusExecucao.EM_REPARO, null, null, 0, 10)).content())
                .extracting(Execucao::getOsUuid).containsExactly(b.getOsUuid(), a.getOsUuid());
        assertThat(execucoes.listar(new FiltroExecucao(null, null, mecanico, 0, 10)).content())
                .extracting(Execucao::getOsUuid).containsExactly(a.getOsUuid());
        var todas = execucoes.listar(new FiltroExecucao(null, null, null, 0, 2));
        assertThat(todas.totalElements()).isEqualTo(3);
        assertThat(todas.content()).hasSize(2);
        assertThat(execucoes.listarPorStatuses(List.of(StatusExecucao.FINALIZADA), 10)).hasSize(1);
        assertThat(execucoes.listarPorStatuses(List.of(), 10)).isEmpty();
    }

    @Test
    void deveRejeitarGravacaoComVersaoDesatualizadaComConflito() {
        Execucao e = execucao(StatusExecucao.AGUARDANDO_DIAGNOSTICO, 5, T0);
        gravar(e);
        Execucao copiaA = execucoes.buscarPorOsUuid(e.getOsUuid()).orElseThrow();
        Execucao copiaB = execucoes.buscarPorOsUuid(e.getOsUuid()).orElseThrow();

        copiaA.alterarPrioridade(PrioridadeExecucao.de(9), null, T0);
        gravar(copiaA);
        copiaB.alterarPrioridade(PrioridadeExecucao.de(1), null, T0);

        assertThatThrownBy(() -> gravar(copiaB))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(409);
        assertThat(execucoes.buscarPorOsUuid(e.getOsUuid()).orElseThrow().getPrioridade().getValor()).isEqualTo(9);
        assertThat(copiaA.getVersion()).isEqualTo(1L);
    }

    @Test
    void deveRejeitarCriacaoDeExecucaoJaExistente() {
        Execucao e = execucao(StatusExecucao.AGUARDANDO_DIAGNOSTICO, 5, T0);
        gravar(e);
        Execucao duplicada = Execucao.criar(e.getOsUuid(), UUID.randomUUID(), UUID.randomUUID(), "x", null, T0);

        assertThatThrownBy(() -> gravar(duplicada))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(409);
    }

    @Test
    void deveGravarExecucaoHistoricoOutboxEProcessadoNaMesmaTransacao() {
        Execucao e = Execucao.criar(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "d", null, T0);
        UUID eventId = UUID.randomUUID();
        OutboxEvent saida = OutboxEvent.pendente(eventId, e.getOsUuid(), "ExecucaoFinalizada", "{\"a\":1}", T0);
        UUID processado = UUID.randomUUID();

        persistencia.gravar(new MudancaExecucao(e, List.of(e.eventoAdmissao(OrigemEvento.EVENTO_OS, null, T0)),
                List.of(saida), new MudancaExecucao.EventoProcessado(processado, "OrdemDeServicoCriada"), T0));

        assertThat(execucoes.buscarPorOsUuid(e.getOsUuid())).isPresent();
        assertThat(historico.listarPorOsUuid(e.getOsUuid(), 0, 10).content()).hasSize(1);
        assertThat(outbox.buscarPorEventId(eventId)).isPresent();
        assertThat(processados.jaProcessado(processado)).isTrue();
        assertThat(processados.jaProcessado(UUID.randomUUID())).isFalse();
    }

    @Test
    void deveAbortarTudoQuandoEventoJaFoiProcessado() {
        UUID processado = UUID.randomUUID();
        Execucao primeira = Execucao.criar(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "d", null, T0);
        persistencia.gravar(new MudancaExecucao(primeira, List.of(), List.of(),
                new MudancaExecucao.EventoProcessado(processado, "X"), T0));
        Execucao segunda = Execucao.criar(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "d", null, T0);

        assertThatThrownBy(() -> persistencia.gravar(new MudancaExecucao(segunda, List.of(), List.of(),
                new MudancaExecucao.EventoProcessado(processado, "X"), T0)))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(409);
        assertThat(execucoes.buscarPorOsUuid(segunda.getOsUuid())).isEmpty();
    }

    @Test
    void deveManterHistoricoDoMaisRecenteParaOMaisAntigoSemColisaoDeChave() {
        Execucao e = Execucao.criar(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "d", null, T0);
        persistencia.gravar(MudancaExecucao.comando(e, List.of(e.eventoAdmissao(OrigemEvento.COMANDO_API, null, T0)),
                List.of(), T0));
        // mesmo instante, versões diferentes: a SK inclui a versão e não colide
        e.alterarPrioridade(PrioridadeExecucao.de(9), "a", T0).ifPresent(ev ->
                persistencia.gravar(MudancaExecucao.comando(e, List.of(ev), List.of(), T0)));
        e.alterarPrioridade(PrioridadeExecucao.de(1), "b", T0).ifPresent(ev ->
                persistencia.gravar(MudancaExecucao.comando(e, List.of(ev), List.of(), T0)));

        var eventos = historico.listarPorOsUuid(e.getOsUuid(), 0, 10);

        assertThat(eventos.totalElements()).isEqualTo(3);
        assertThat(eventos.content().get(0).getObservacao()).isEqualTo("b");
        assertThat(historico.listarPorOsUuid(e.getOsUuid(), 1, 2).content()).hasSize(1);
    }

    @Test
    void deveTratarOutboxPendentePublicadoFalhaEReenfileirar() {
        UUID id = UUID.randomUUID();
        UUID os = UUID.randomUUID();
        Execucao e = Execucao.criar(os, UUID.randomUUID(), UUID.randomUUID(), "d", null, T0);
        persistencia.gravar(MudancaExecucao.comando(e, List.of(),
                List.of(OutboxEvent.pendente(id, os, "ExecucaoFinalizada", "{}", T0)), T0));
        assertThat(outbox.buscarPendentes(10)).extracting(OutboxEvent::eventId).containsExactly(id);

        assertThat(outbox.registrarFalha(id, "erro 1", 2, T0)).isFalse();
        assertThat(outbox.buscarPorEventId(id).orElseThrow().attempts()).isEqualTo(1);
        assertThat(outbox.registrarFalha(id, "erro 2", 2, T0)).isTrue();
        OutboxEvent falhou = outbox.buscarPorEventId(id).orElseThrow();
        assertThat(falhou.status()).isEqualTo(StatusOutboxEvent.FAILED);
        assertThat(falhou.lastError()).isEqualTo("erro 2");
        assertThat(outbox.buscarPendentes(10)).isEmpty();

        outbox.reenfileirar(id, T0);
        OutboxEvent novo = outbox.buscarPorEventId(id).orElseThrow();
        assertThat(novo.status()).isEqualTo(StatusOutboxEvent.PENDING);
        assertThat(novo.attempts()).isZero();
        assertThat(outbox.buscarPendentes(10)).hasSize(1);

        outbox.marcarPublicado(id, T0.plusMinutes(1));
        OutboxEvent publicado = outbox.buscarPorEventId(id).orElseThrow();
        assertThat(publicado.status()).isEqualTo(StatusOutboxEvent.PUBLISHED);
        assertThat(publicado.publishedAt()).isEqualTo(T0.plusMinutes(1));
        assertThat(outbox.buscarPendentes(10)).isEmpty();
        var item = dynamo.client.getItem(GetItemRequest.builder().tableName("outbox_events")
                .key(Map.of("EVENT_ID", Attr.s(id.toString()))).build()).item();
        assertThat(item).containsKey("TTL").doesNotContainKey("STATUS_PENDENTE");
    }

    @Test
    void deveReenfileirarOutboxNaMesmaTransacaoDaExecucao() {
        Execucao e = Execucao.criar(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "d", null, T0);
        UUID id = UUID.randomUUID();
        persistencia.gravar(MudancaExecucao.comando(e, List.of(),
                List.of(OutboxEvent.pendente(id, e.getOsUuid(), "ExecucaoFinalizada", "{}", T0)), T0));
        outbox.registrarFalha(id, "erro", 1, T0);
        assertThat(outbox.buscarPorEventId(id).orElseThrow().status()).isEqualTo(StatusOutboxEvent.FAILED);

        e.alterarPrioridade(PrioridadeExecucao.de(1), "x", T0).ifPresent(ev ->
                persistencia.gravar(MudancaExecucao.comReenfileiramento(e, List.of(ev), id, T0)));

        assertThat(execucoes.buscarPorOsUuid(e.getOsUuid()).orElseThrow().getPrioridade().getValor()).isEqualTo(1);
        assertThat(outbox.buscarPorEventId(id).orElseThrow().status()).isEqualTo(StatusOutboxEvent.PENDING);
        assertThat(outbox.buscarPendentes(10)).hasSize(1);
    }

    @Test
    void deveDesfazerAExecucaoQuandoOEventoAReenfileirarNaoExiste() {
        Execucao e = Execucao.criar(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "d", null, T0);
        persistencia.gravar(MudancaExecucao.comando(e, List.of(), List.of(), T0));

        assertThatThrownBy(() -> e.alterarPrioridade(PrioridadeExecucao.de(1), "x", T0).ifPresent(ev ->
                persistencia.gravar(MudancaExecucao.comReenfileiramento(e, List.of(ev), UUID.randomUUID(), T0))))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(404);
        assertThat(execucoes.buscarPorOsUuid(e.getOsUuid()).orElseThrow().getPrioridade().getValor())
                .isNotEqualTo(1);
    }

    @Test
    void deveContarTentativasConcorrentesSemPerdaComAddAtomico() throws Exception {
        UUID id = UUID.randomUUID();
        UUID os = UUID.randomUUID();
        Execucao e = Execucao.criar(os, UUID.randomUUID(), UUID.randomUUID(), "d", null, T0);
        persistencia.gravar(MudancaExecucao.comando(e, List.of(),
                List.of(OutboxEvent.pendente(id, os, "ExecucaoFinalizada", "{}", T0)), T0));

        var pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        try {
            List<java.util.concurrent.Future<Boolean>> resultados = new java.util.ArrayList<>();
            for (int i = 0; i < 8; i++) {
                resultados.add(pool.submit(() -> outbox.registrarFalha(id, "erro", 8, T0)));
            }
            int definitivas = 0;
            for (var r : resultados) {
                if (r.get()) {
                    definitivas++;
                }
            }
            assertThat(definitivas).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
        OutboxEvent final_ = outbox.buscarPorEventId(id).orElseThrow();
        assertThat(final_.attempts()).isEqualTo(8);
        assertThat(final_.status()).isEqualTo(StatusOutboxEvent.FAILED);
    }

    @Test
    void deveResponder404AoReenfileirarEventoInexistente() {
        assertThatThrownBy(() -> outbox.reenfileirar(UUID.randomUUID(), T0))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(404);
        assertThatThrownBy(() -> outbox.registrarFalha(UUID.randomUUID(), "x", 1, T0))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(404);
    }
}
