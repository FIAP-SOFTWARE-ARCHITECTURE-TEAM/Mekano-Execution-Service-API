package com.fiap.mekano.execution.application.service;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.port.out.MudancaExecucao;
import com.fiap.mekano.execution.domain.port.out.OsClientPort;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;
import com.fiap.mekano.execution.domain.valueobject.StatusOs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FinalizacaoMonitorServiceTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 12, 10, 0);

    private MemoriaExecucao memoria;
    private OsClientPort os;
    private FinalizacaoMonitorService monitor;

    @BeforeEach
    void setUp() {
        memoria = new MemoriaExecucao();
        os = mock(OsClientPort.class);
        monitor = new FinalizacaoMonitorService(memoria, memoria, os, () -> AGORA, 10);
    }

    private Execucao execucao(StatusExecucao status, LocalDateTime solicitadaEm) {
        Execucao e = Execucao.reconstitute(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), "d", status, FaseExecucao.ENCERRAMENTO, null, PrioridadeExecucao.padrao(),
                null, null, null, AGORA.minusHours(2), null, null, null, solicitadaEm, null, null, null,
                AGORA.minusHours(2), false, null, null);
        memoria.gravar(MudancaExecucao.comando(e, List.of(), List.of(), AGORA));
        return e;
    }

    @Test
    void naoDeveVerificarFinalizacaoDentroDoTimeout() {
        Execucao e = execucao(StatusExecucao.FINALIZACAO_SOLICITADA, AGORA.minusMinutes(5));

        assertThat(monitor.verificarPendentes()).isZero();
        assertThat(memoria.execucoes.get(e.getOsUuid()).getStatus()).isEqualTo(StatusExecucao.FINALIZACAO_SOLICITADA);
    }

    @Test
    void deveConfirmarFinalizacaoQuandoOsJaEstaFinalizada() {
        Execucao e = execucao(StatusExecucao.FINALIZACAO_SOLICITADA, AGORA.minusMinutes(30));
        when(os.consultarStatus(e.getOsUuid())).thenReturn(new StatusOs(e.getOsUuid(), "FINALIZADA"));

        assertThat(monitor.verificarPendentes()).isEqualTo(1);
        assertThat(e.getStatus()).isEqualTo(StatusExecucao.FINALIZADA);
        assertThat(memoria.historico).hasSize(1);
    }

    @Test
    void deveMarcarFalhaQuandoOsNaoConfirmaAposTimeout() {
        Execucao e = execucao(StatusExecucao.FINALIZACAO_SOLICITADA, AGORA.minusMinutes(30));
        when(os.consultarStatus(e.getOsUuid())).thenReturn(new StatusOs(e.getOsUuid(), "EM_EXECUCAO"));

        assertThat(monitor.verificarPendentes()).isEqualTo(1);
        assertThat(e.getStatus()).isEqualTo(StatusExecucao.FALHA_FINALIZACAO);
    }

    @Test
    void devePreservarEstadoQuandoOsEstaIndisponivel() {
        Execucao e = execucao(StatusExecucao.FINALIZACAO_SOLICITADA, AGORA.minusMinutes(30));
        when(os.consultarStatus(e.getOsUuid())).thenThrow(AppException.indisponivel("fora"));

        assertThat(monitor.verificarPendentes()).isZero();
        assertThat(e.getStatus()).isEqualTo(StatusExecucao.FINALIZACAO_SOLICITADA);
    }

    @Test
    void deveReconciliarSolicitadasEFalhasJaFinalizadasNoOs() {
        Execucao solicitada = execucao(StatusExecucao.FINALIZACAO_SOLICITADA, AGORA.minusMinutes(1));
        Execucao falha = execucao(StatusExecucao.FALHA_FINALIZACAO, AGORA.minusHours(1));
        when(os.consultarStatus(solicitada.getOsUuid())).thenReturn(new StatusOs(solicitada.getOsUuid(), "FINALIZADA"));
        when(os.consultarStatus(falha.getOsUuid())).thenReturn(new StatusOs(falha.getOsUuid(), "EM_EXECUCAO"));

        assertThat(monitor.reconciliar()).isEqualTo(1);
        assertThat(solicitada.getStatus()).isEqualTo(StatusExecucao.FINALIZADA);
        assertThat(falha.getStatus()).isEqualTo(StatusExecucao.FALHA_FINALIZACAO);
    }

    @Test
    void deveIgnorarConflitoDeVersaoSemQuebrarOCiclo() {
        Execucao e = execucao(StatusExecucao.FINALIZACAO_SOLICITADA, AGORA.minusMinutes(30));
        when(os.consultarStatus(e.getOsUuid())).thenReturn(new StatusOs(e.getOsUuid(), "FINALIZADA"));
        memoria.falhaNaProximaGravacao = AppException.concorrencia("versão");

        assertThat(monitor.reconciliar()).isZero();
    }
}
