package com.fiap.mekano.execution.application.service;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.ExecucaoEvento;
import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.model.TipoEventoExecucao;
import com.fiap.mekano.execution.domain.port.out.ExecucaoEventoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.ExecucaoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.OsClientPort;
import com.fiap.mekano.execution.domain.port.out.RelogioPort;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;
import com.fiap.mekano.execution.domain.valueobject.StatusOs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Testes do monitor de timeout e reconciliação da finalização.
 */
@ExtendWith(MockitoExtension.class)
class FinalizacaoMonitorServiceTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 12, 18, 0);
    private static final UUID OS = UUID.fromString("77777777-7777-7777-7777-777777777777");
    private static final UUID CLIENTE = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID VEICULO = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @Mock
    private ExecucaoRepositoryPort execucaoRepository;
    @Mock
    private ExecucaoEventoRepositoryPort eventoRepository;
    @Mock
    private OsClientPort osClientPort;
    @Mock
    private RelogioPort relogio;

    private FinalizacaoMonitorService service;

    @BeforeEach
    void setUp() {
        service = new FinalizacaoMonitorService(execucaoRepository, eventoRepository, osClientPort,
                relogio, 10);
    }

    @Test
    void deveConfirmarFinalizacaoQuandoOsJaEstaFinalizada() {
        Execucao execucao = execucaoEm(StatusExecucao.FINALIZACAO_SOLICITADA, AGORA.minusMinutes(30));
        when(execucaoRepository.listarPorStatuses(List.of(StatusExecucao.FINALIZACAO_SOLICITADA), 50))
                .thenReturn(List.of(execucao));
        when(relogio.agora()).thenReturn(AGORA);
        when(osClientPort.consultarStatus(OS)).thenReturn(new StatusOs(OS, "FINALIZADA"));

        int alteradas = service.verificarPendentes();

        assertThat(alteradas).isEqualTo(1);
        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.FINALIZADA);
        ArgumentCaptor<ExecucaoEvento> evento = ArgumentCaptor.forClass(ExecucaoEvento.class);
        verify(eventoRepository).salvar(evento.capture());
        assertThat(evento.getValue().getTipoEvento())
                .isEqualTo(TipoEventoExecucao.FINALIZACAO_CONFIRMADA);
        verify(execucaoRepository).salvar(execucao);
    }

    @Test
    void deveMarcarFalhaQuandoOsNaoConfirmouNoPrazo() {
        Execucao execucao = execucaoEm(StatusExecucao.FINALIZACAO_SOLICITADA, AGORA.minusMinutes(30));
        when(execucaoRepository.listarPorStatuses(List.of(StatusExecucao.FINALIZACAO_SOLICITADA), 50))
                .thenReturn(List.of(execucao));
        when(relogio.agora()).thenReturn(AGORA);
        when(osClientPort.consultarStatus(OS)).thenReturn(new StatusOs(OS, "EM_EXECUCAO"));

        int alteradas = service.verificarPendentes();

        assertThat(alteradas).isEqualTo(1);
        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.FALHA_FINALIZACAO);
        ArgumentCaptor<ExecucaoEvento> evento = ArgumentCaptor.forClass(ExecucaoEvento.class);
        verify(eventoRepository).salvar(evento.capture());
        assertThat(evento.getValue().getTipoEvento()).isEqualTo(TipoEventoExecucao.FINALIZACAO_FALHOU);
    }

    @Test
    void naoDeveAvaliarFinalizacaoDentroDoTimeout() {
        Execucao execucao = execucaoEm(StatusExecucao.FINALIZACAO_SOLICITADA, AGORA.minusMinutes(2));
        when(execucaoRepository.listarPorStatuses(List.of(StatusExecucao.FINALIZACAO_SOLICITADA), 50))
                .thenReturn(List.of(execucao));
        when(relogio.agora()).thenReturn(AGORA);

        int alteradas = service.verificarPendentes();

        assertThat(alteradas).isZero();
        verify(osClientPort, never()).consultarStatus(any());
        verify(execucaoRepository, never()).salvar(any());
    }

    @Test
    void devePreservarEstadoQuandoConsultaAoOsFalha() {
        Execucao execucao = execucaoEm(StatusExecucao.FINALIZACAO_SOLICITADA, AGORA.minusMinutes(30));
        when(execucaoRepository.listarPorStatuses(List.of(StatusExecucao.FINALIZACAO_SOLICITADA), 50))
                .thenReturn(List.of(execucao));
        when(relogio.agora()).thenReturn(AGORA);
        when(osClientPort.consultarStatus(OS))
                .thenThrow(AppException.indisponivel("fora"));

        int alteradas = service.verificarPendentes();

        assertThat(alteradas).isZero();
        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.FINALIZACAO_SOLICITADA);
        verify(execucaoRepository, never()).salvar(any());
    }

    @Test
    void deveReconciliarExecucoesPendentesEFalhas() {
        Execucao pendente = execucaoEm(StatusExecucao.FINALIZACAO_SOLICITADA, AGORA.minusMinutes(30));
        Execucao falha = execucaoEm(StatusExecucao.FALHA_FINALIZACAO, AGORA.minusMinutes(60));
        when(execucaoRepository.listarPorStatuses(
                List.of(StatusExecucao.FINALIZACAO_SOLICITADA, StatusExecucao.FALHA_FINALIZACAO), 50))
                .thenReturn(List.of(pendente, falha));
        when(osClientPort.consultarStatus(OS)).thenReturn(new StatusOs(OS, "EM_EXECUCAO"));

        int alteradas = service.reconciliar();

        assertThat(alteradas).isZero();
        assertThat(pendente.getStatus()).isEqualTo(StatusExecucao.FINALIZACAO_SOLICITADA);
        assertThat(falha.getStatus()).isEqualTo(StatusExecucao.FALHA_FINALIZACAO);
        verify(execucaoRepository, never()).salvar(any());
    }

    @Test
    void deveReconciliarFalhaConfirmadaPeloOs() {
        Execucao falha = execucaoEm(StatusExecucao.FALHA_FINALIZACAO, AGORA.minusMinutes(60));
        when(execucaoRepository.listarPorStatuses(
                List.of(StatusExecucao.FINALIZACAO_SOLICITADA, StatusExecucao.FALHA_FINALIZACAO), 50))
                .thenReturn(List.of(falha));
        when(relogio.agora()).thenReturn(AGORA);
        when(osClientPort.consultarStatus(OS)).thenReturn(new StatusOs(OS, "FINALIZADA"));

        int alteradas = service.reconciliar();

        assertThat(alteradas).isEqualTo(1);
        assertThat(falha.getStatus()).isEqualTo(StatusExecucao.FINALIZADA);
    }

    @Test
    void naoDeveConsultarSemCandidatas() {
        when(execucaoRepository.listarPorStatuses(List.of(StatusExecucao.FINALIZACAO_SOLICITADA), 50))
                .thenReturn(List.of());

        assertThat(service.verificarPendentes()).isZero();
        verify(osClientPort, never()).consultarStatus(any());
    }

    private Execucao execucaoEm(StatusExecucao status, LocalDateTime solicitadaEm) {
        return Execucao.reconstitute(1L, UUID.randomUUID(), OS, CLIENTE, VEICULO, "desc",
                status, FaseExecucao.ENCERRAMENTO, null, PrioridadeExecucao.padrao(), null,
                null, null, AGORA.minusDays(1), AGORA.minusDays(1), AGORA.minusDays(1),
                AGORA.minusDays(1), solicitadaEm, null, null, null, 0L);
    }
}
