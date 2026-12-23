package com.fiap.mekano.execution.application.service;

import com.fiap.mekano.execution.domain.event.EventoDesconhecido;
import com.fiap.mekano.execution.domain.event.OrdemDeServicoCriadaEvento;
import com.fiap.mekano.execution.domain.event.OsCanceladaEvento;
import com.fiap.mekano.execution.domain.event.OsExecucaoIniciadaEvento;
import com.fiap.mekano.execution.domain.event.OsFinalizadaEvento;
import com.fiap.mekano.execution.domain.event.OsTransitionedEvento;
import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.FilaStatus;
import com.fiap.mekano.execution.domain.model.OrigemEvento;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.port.in.ResultadoProcessamento;
import com.fiap.mekano.execution.domain.port.out.MudancaExecucao;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OsEventServiceTest {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 12, 8, 0);
    private static final UUID OS = UUID.fromString("77777777-7777-7777-7777-777777777777");

    private MemoriaExecucao memoria;
    private OsEventService service;

    @BeforeEach
    void setUp() {
        memoria = new MemoriaExecucao();
        service = new OsEventService(memoria, memoria, memoria, () -> T0.plusHours(5));
    }

    private Execucao existente(StatusExecucao status, int prioridade) {
        FaseExecucao fase = status.fasePadrao();
        Execucao e = Execucao.reconstitute(UUID.randomUUID(), OS, UUID.randomUUID(), UUID.randomUUID(), "d",
                status, fase, null, PrioridadeExecucao.de(prioridade), null, null, null, T0, null, null, null,
                null, null, null, null, T0, status.filaStatus() != null, null, null);
        memoria.gravar(MudancaExecucao.comando(e, List.of(), List.of(), T0));
        return e;
    }

    private OsTransitionedEvento transicao(String de, String para) {
        return new OsTransitionedEvento(UUID.randomUUID(), OS, de, para, null, T0.plusHours(1));
    }

    @Test
    void deveAdmitirExecucaoPeloEventoDeCriacaoComOrigemEventoOs() {
        UUID eventId = UUID.randomUUID();

        ResultadoProcessamento r = service.processar(new OrdemDeServicoCriadaEvento(eventId, OS,
                UUID.randomUUID(), UUID.randomUUID(), "ruído", T0));

        assertThat(r).isEqualTo(ResultadoProcessamento.PROCESSADO);
        Execucao e = memoria.execucoes.get(OS);
        assertThat(e.getStatus()).isEqualTo(StatusExecucao.AGUARDANDO_DIAGNOSTICO);
        assertThat(e.getEntrouEm()).isEqualTo(T0);
        assertThat(memoria.historico).singleElement()
                .satisfies(h -> assertThat(h.getOrigem()).isEqualTo(OrigemEvento.EVENTO_OS));
        assertThat(memoria.processados).contains(eventId);
    }

    @Test
    void deveSerIdempotentePorEventId() {
        OrdemDeServicoCriadaEvento evento = new OrdemDeServicoCriadaEvento(UUID.randomUUID(), OS,
                UUID.randomUUID(), UUID.randomUUID(), "ruído", T0);
        service.processar(evento);
        int gravacoes = memoria.gravacoes;

        assertThat(service.processar(evento)).isEqualTo(ResultadoProcessamento.DUPLICADO);
        assertThat(memoria.gravacoes).isEqualTo(gravacoes);
    }

    @Test
    void deveIgnorarCriacaoDeOsJaAdmitidaMarcandoComoProcessado() {
        existente(StatusExecucao.AGUARDANDO_DIAGNOSTICO, 5);
        UUID eventId = UUID.randomUUID();

        ResultadoProcessamento r = service.processar(new OrdemDeServicoCriadaEvento(eventId, OS,
                UUID.randomUUID(), UUID.randomUUID(), "outro", T0));

        assertThat(r).isEqualTo(ResultadoProcessamento.IGNORADO);
        assertThat(memoria.processados).contains(eventId);
    }

    @Test
    void deveSairDaFilaQuandoOsVoltaDeAguardandoExecucaoParaAguardandoAprovacao() {
        Execucao e = existente(StatusExecucao.AGUARDANDO_REPARO, 8);

        ResultadoProcessamento r = service.processar(transicao("AGUARDANDO_EXECUCAO", "AGUARDANDO_APROVACAO"));

        assertThat(r).isEqualTo(ResultadoProcessamento.PROCESSADO);
        assertThat(e.getStatus()).isEqualTo(StatusExecucao.AGUARDANDO_APROVACAO);
        assertThat(e.estaNaFila()).isFalse();
        assertThat(e.getPrioridade().getValor()).isEqualTo(8);
        assertThat(memoria.historico).singleElement()
                .satisfies(h -> assertThat(h.getOrigem()).isEqualTo(OrigemEvento.RECONCILIACAO));
    }

    @Test
    void deveRecriarNaFilaNaReaprovacaoComNovaDataEPrioridadePreservada() {
        Execucao e = existente(StatusExecucao.AGUARDANDO_REPARO, 8);
        service.processar(transicao("AGUARDANDO_EXECUCAO", "AGUARDANDO_APROVACAO"));

        service.processar(new OsTransitionedEvento(UUID.randomUUID(), OS, "AGUARDANDO_APROVACAO",
                "AGUARDANDO_EXECUCAO", null, T0.plusHours(3)));

        assertThat(e.getStatus()).isEqualTo(StatusExecucao.AGUARDANDO_REPARO);
        assertThat(e.estaNaFila()).isTrue();
        assertThat(e.getEntrouEm()).isEqualTo(T0.plusHours(3));
        assertThat(e.getPrioridade().getValor()).isEqualTo(8);
        assertThat(e.filaStatus()).contains(FilaStatus.AGUARDANDO_EXECUCAO);
    }

    @Test
    void deveReabrirExecucaoFinalizadaQuandoOsVoltaDeFinalizadaPorFalhaDeCobranca() {
        Execucao e = existente(StatusExecucao.FINALIZADA, 6);

        ResultadoProcessamento r = service.processar(transicao("FINALIZADA", "EM_EXECUCAO"));

        assertThat(r).isEqualTo(ResultadoProcessamento.PROCESSADO);
        assertThat(e.getStatus()).isEqualTo(StatusExecucao.EM_REPARO);
        assertThat(e.estaNaFila()).isTrue();
        assertThat(e.getEntrouEm()).isEqualTo(T0);
        assertThat(e.getPrioridade().getValor()).isEqualTo(6);
        assertThat(e.filaStatus()).contains(FilaStatus.EM_EXECUCAO);
    }

    @Test
    void deveAplicarTransicoesDoOsComoReconciliacao() {
        Execucao e = existente(StatusExecucao.AGUARDANDO_DIAGNOSTICO, 5);

        service.processar(transicao("ABERTA", "EM_DIAGNOSTICO"));

        assertThat(e.getStatus()).isEqualTo(StatusExecucao.EM_DIAGNOSTICO);
    }

    @Test
    void deveIgnorarTransicaoSemExecucaoLocalOuStatusDesconhecido() {
        assertThat(service.processar(transicao("ABERTA", "EM_DIAGNOSTICO"))).isEqualTo(ResultadoProcessamento.IGNORADO);
        existente(StatusExecucao.AGUARDANDO_DIAGNOSTICO, 5);
        assertThat(service.processar(transicao("ABERTA", "QUALQUER"))).isEqualTo(ResultadoProcessamento.IGNORADO);
    }

    @Test
    void deveConfirmarInicioDeExecucaoPeloMecanico() {
        Execucao e = existente(StatusExecucao.AGUARDANDO_REPARO, 5);
        UUID mecanico = UUID.randomUUID();

        ResultadoProcessamento r = service.processar(new OsExecucaoIniciadaEvento(UUID.randomUUID(), OS, mecanico,
                null, T0.plusHours(1)));

        assertThat(r).isEqualTo(ResultadoProcessamento.PROCESSADO);
        assertThat(e.getStatus()).isEqualTo(StatusExecucao.EM_REPARO);
        assertThat(e.getMecanicoUuid()).isEqualTo(mecanico);
    }

    @Test
    void deveConfirmarFinalizacaoPeloEventoOSFinalizadaSaindoDaFila() {
        Execucao e = existente(StatusExecucao.FINALIZACAO_SOLICITADA, 5);

        ResultadoProcessamento r = service.processar(new OsFinalizadaEvento(UUID.randomUUID(), OS,
                UUID.randomUUID(), UUID.randomUUID(), BigDecimal.TEN, T0.plusHours(1)));

        assertThat(r).isEqualTo(ResultadoProcessamento.PROCESSADO);
        assertThat(e.getStatus()).isEqualTo(StatusExecucao.FINALIZADA);
        assertThat(e.estaNaFila()).isFalse();
    }

    @Test
    void deveCancelarExecucaoRemovendoDaFilaEEmUmaSoGravacao() {
        Execucao e = existente(StatusExecucao.EM_REPARO, 5);
        int antes = memoria.gravacoes;

        ResultadoProcessamento r = service.processar(new OsCanceladaEvento(UUID.randomUUID(), OS, "cliente", T0));

        assertThat(r).isEqualTo(ResultadoProcessamento.PROCESSADO);
        assertThat(e.getStatus()).isEqualTo(StatusExecucao.CANCELADA);
        assertThat(e.estaNaFila()).isFalse();
        assertThat(memoria.gravacoes).isEqualTo(antes + 1);
    }

    @Test
    void deveIgnorarEventoDesconhecidoMarcandoOEventIdComoProcessado() {
        UUID eventId = UUID.randomUUID();

        ResultadoProcessamento r = service.processar(new EventoDesconhecido(eventId, OS, "Outro", T0));

        assertThat(r).isEqualTo(ResultadoProcessamento.IGNORADO);
        assertThat(memoria.processados).contains(eventId);
    }

    @Test
    void deveTratarCorridaDeDuplicidadeNaGravacaoComoDuplicado() {
        UUID eventId = UUID.randomUUID();
        OrdemDeServicoCriadaEvento evento = new OrdemDeServicoCriadaEvento(eventId, OS, UUID.randomUUID(),
                UUID.randomUUID(), "d", T0);
        // simula outra instância processando o mesmo evento entre a checagem e a gravação
        memoria.falhaNaProximaGravacao = AppException.conflito("duplicado");
        memoria.processados.add(eventId);

        assertThat(service.processar(evento)).isEqualTo(ResultadoProcessamento.DUPLICADO);
    }

    @Test
    void devePropagarFalhaDeGravacaoParaReentregaDaMensagem() {
        memoria.falhaNaProximaGravacao = AppException.concorrencia("versão");

        assertThatThrownBy(() -> service.processar(new OrdemDeServicoCriadaEvento(UUID.randomUUID(), OS,
                UUID.randomUUID(), UUID.randomUUID(), "d", T0)))
                .isInstanceOf(AppException.class);
        assertThat(memoria.execucoes).isEmpty();
    }

    @Test
    void deveRejeitarEventoNuloOuSemEventId() {
        assertThatThrownBy(() -> service.processar(null)).isInstanceOf(AppException.class);
        assertThatThrownBy(() -> service.processar(new EventoDesconhecido(null, OS, "X", T0)))
                .isInstanceOf(RuntimeException.class);
    }
}
