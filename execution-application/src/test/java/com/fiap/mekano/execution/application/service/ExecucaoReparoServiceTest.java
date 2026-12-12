package com.fiap.mekano.execution.application.service;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.ExecucaoEvento;
import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.OutboxEvent;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.model.TipoEventoExecucao;
import com.fiap.mekano.execution.domain.port.in.command.FinalizarExecucaoCommand;
import com.fiap.mekano.execution.domain.port.in.command.IniciarReparoCommand;
import com.fiap.mekano.execution.domain.port.in.command.PausarExecucaoCommand;
import com.fiap.mekano.execution.domain.port.in.command.ReprocessarFinalizacaoCommand;
import com.fiap.mekano.execution.domain.port.in.command.RetomarExecucaoCommand;
import com.fiap.mekano.execution.domain.port.in.query.ResultadoFinalizacao;
import com.fiap.mekano.execution.domain.port.out.ExecucaoEventoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.ExecucaoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.OsClientPort;
import com.fiap.mekano.execution.domain.port.out.OutboxEventPort;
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
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExecucaoReparoServiceTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 12, 18, 0);
    private static final UUID OS = UUID.fromString("77777777-7777-7777-7777-777777777777");
    private static final UUID CLIENTE = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID VEICULO = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID MECANICO = UUID.fromString("99999999-9999-9999-9999-999999999999");

    @Mock
    private ExecucaoRepositoryPort execucaoRepository;
    @Mock
    private ExecucaoEventoRepositoryPort eventoRepository;
    @Mock
    private RelogioPort relogio;
    @Mock
    private OsClientPort osClientPort;
    @Mock
    private OutboxEventPort outboxEventPort;

    private ExecucaoService service;

    @BeforeEach
    void setUp() {
        service = new ExecucaoService(execucaoRepository, eventoRepository, relogio, osClientPort,
                outboxEventPort, true);
    }

    @Test
    void deveIniciarReparoChamandoOsEGravandoHistorico() {
        Execucao execucao = execucaoEm(StatusExecucao.AGUARDANDO_REPARO, FaseExecucao.REPARO);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(execucao));
        when(relogio.agora()).thenReturn(AGORA);
        when(execucaoRepository.salvar(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Execucao atualizada = service.iniciarReparo(
                new IniciarReparoCommand(OS, MECANICO, "Início do reparo"));

        assertThat(atualizada.getStatus()).isEqualTo(StatusExecucao.EM_REPARO);
        assertThat(atualizada.getMecanicoUuid()).isEqualTo(MECANICO);
        assertThat(atualizada.getReparoIniciadoEm()).isEqualTo(AGORA);

        verify(osClientPort).iniciarExecucao(OS, MECANICO, "Início do reparo");
        ArgumentCaptor<ExecucaoEvento> evento = ArgumentCaptor.forClass(ExecucaoEvento.class);
        verify(eventoRepository).salvar(evento.capture());
        assertThat(evento.getValue().getTipoEvento()).isEqualTo(TipoEventoExecucao.REPARO_INICIADO);
        verifyNoInteractions(outboxEventPort);
    }

    @Test
    void deveReconciliar422QuandoOsJaEstaEmExecucao() {
        Execucao execucao = execucaoEm(StatusExecucao.AGUARDANDO_REPARO, FaseExecucao.REPARO);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(execucao));
        when(relogio.agora()).thenReturn(AGORA);
        when(execucaoRepository.salvar(any())).thenAnswer(invocation -> invocation.getArgument(0));
        doThrow(AppException.transicaoInvalida("recusado"))
                .when(osClientPort).iniciarExecucao(OS, MECANICO, null);
        when(osClientPort.consultarStatus(OS)).thenReturn(new StatusOs(OS, "EM_EXECUCAO"));

        Execucao atualizada = service.iniciarReparo(new IniciarReparoCommand(OS, MECANICO, null));

        assertThat(atualizada.getStatus()).isEqualTo(StatusExecucao.EM_REPARO);
        verify(osClientPort).consultarStatus(OS);
    }

    @Test
    void deveFalharQuandoOsRecusaInicioEmOutroStatus() {
        Execucao execucao = execucaoEm(StatusExecucao.AGUARDANDO_REPARO, FaseExecucao.REPARO);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(execucao));
        doThrow(AppException.transicaoInvalida("recusado"))
                .when(osClientPort).iniciarExecucao(OS, MECANICO, null);
        when(osClientPort.consultarStatus(OS)).thenReturn(new StatusOs(OS, "AGUARDANDO_EXECUCAO"));

        assertThatThrownBy(() -> service.iniciarReparo(new IniciarReparoCommand(OS, MECANICO, null)))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(422);

        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.AGUARDANDO_REPARO);
        verify(execucaoRepository, never()).salvar(any());
        verifyNoInteractions(eventoRepository);
    }

    @Test
    void deveExigirMecanicoNoInicioDoReparo() {
        assertThatThrownBy(() -> service.iniciarReparo(new IniciarReparoCommand(OS, null, null)))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(400);

        verifyNoInteractions(execucaoRepository, eventoRepository, osClientPort, outboxEventPort);
    }

    @Test
    void devePausarERetomarSemChamarOs() {
        Execucao execucao = execucaoEm(StatusExecucao.EM_REPARO, FaseExecucao.REPARO);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(execucao));
        when(relogio.agora()).thenReturn(AGORA);
        when(execucaoRepository.salvar(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Execucao pausada = service.pausar(new PausarExecucaoCommand(OS, "Aguardando peça"));
        assertThat(pausada.getStatus()).isEqualTo(StatusExecucao.PAUSADA);
        assertThat(pausada.getMotivoPausa()).isEqualTo("Aguardando peça");

        Execucao retomada = service.retomar(new RetomarExecucaoCommand(OS, "Peça recebida"));
        assertThat(retomada.getStatus()).isEqualTo(StatusExecucao.EM_REPARO);

        verifyNoInteractions(osClientPort, outboxEventPort);
        ArgumentCaptor<ExecucaoEvento> eventos = ArgumentCaptor.forClass(ExecucaoEvento.class);
        verify(eventoRepository, org.mockito.Mockito.times(2)).salvar(eventos.capture());
        assertThat(eventos.getAllValues())
                .extracting(ExecucaoEvento::getTipoEvento)
                .containsExactly(TipoEventoExecucao.EXECUCAO_PAUSADA,
                        TipoEventoExecucao.EXECUCAO_RETOMADA);
    }

    @Test
    void deveSerIdempotenteAoPausarExecucaoJaPausada() {
        Execucao execucao = execucaoEm(StatusExecucao.PAUSADA, FaseExecucao.REPARO);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(execucao));

        Execucao resultado = service.pausar(new PausarExecucaoCommand(OS, "outro motivo"));

        assertThat(resultado).isSameAs(execucao);
        verify(execucaoRepository, never()).salvar(any());
        verifyNoInteractions(eventoRepository, osClientPort, outboxEventPort);
    }

    @Test
    void deveFinalizarGravandoEventoNoOutbox() {
        Execucao execucao = execucaoEm(StatusExecucao.EM_REPARO, FaseExecucao.REPARO);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(execucao));
        when(relogio.agora()).thenReturn(AGORA);
        when(execucaoRepository.salvar(any())).thenAnswer(invocation -> invocation.getArgument(0));

        ResultadoFinalizacao resultado = service.finalizar(
                new FinalizarExecucaoCommand(OS, "Serviço concluído"));

        assertThat(resultado.execucao().getStatus()).isEqualTo(StatusExecucao.FINALIZACAO_SOLICITADA);
        assertThat(resultado.eventId()).isNotNull();

        ArgumentCaptor<OutboxEvent> outbox = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventPort).salvar(outbox.capture());
        OutboxEvent evento = outbox.getValue();
        assertThat(evento.eventId()).isEqualTo(resultado.eventId());
        assertThat(evento.aggregateId()).isEqualTo(OS);
        assertThat(evento.eventType()).isEqualTo("ExecucaoFinalizada");
        assertThat(evento.payload())
                .contains("\"eventId\":\"" + resultado.eventId() + "\"",
                        "\"osUuid\":\"" + OS + "\"",
                        "\"eventType\":\"ExecucaoFinalizada\"",
                        "\"version\":\"1.0\"",
                        "\"observacao\":\"Serviço concluído\"");
        verify(eventoRepository).salvar(any(ExecucaoEvento.class));
    }

    @Test
    void deveReprocessarReenfileirandoOMesmoEventId() {
        Execucao execucao = execucaoEm(StatusExecucao.FALHA_FINALIZACAO, FaseExecucao.ENCERRAMENTO);
        UUID eventId = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        OutboxEvent anterior = OutboxEvent.pendente(eventId, OS, "ExecucaoFinalizada", "{}", AGORA);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(execucao));
        when(relogio.agora()).thenReturn(AGORA);
        when(execucaoRepository.salvar(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(outboxEventPort.buscarUltimoPorAggregateETipo(OS, "ExecucaoFinalizada"))
                .thenReturn(Optional.of(anterior));

        ResultadoFinalizacao resultado = service.reprocessarFinalizacao(
                new ReprocessarFinalizacaoCommand(OS, "retry"));

        assertThat(resultado.execucao().getStatus()).isEqualTo(StatusExecucao.FINALIZACAO_SOLICITADA);
        assertThat(resultado.eventId()).isEqualTo(eventId);
        verify(outboxEventPort).reenfileirar(eventId, AGORA);
        verify(outboxEventPort, never()).salvar(any());
    }

    @Test
    void deveCriarNovoEventoAoReprocessarSemEventoAnterior() {
        Execucao execucao = execucaoEm(StatusExecucao.FALHA_FINALIZACAO, FaseExecucao.ENCERRAMENTO);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(execucao));
        when(relogio.agora()).thenReturn(AGORA);
        when(execucaoRepository.salvar(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(outboxEventPort.buscarUltimoPorAggregateETipo(OS, "ExecucaoFinalizada"))
                .thenReturn(Optional.empty());

        ResultadoFinalizacao resultado = service.reprocessarFinalizacao(
                new ReprocessarFinalizacaoCommand(OS, "retry"));

        assertThat(resultado.eventId()).isNotNull();
        verify(outboxEventPort).salvar(any(OutboxEvent.class));
        verify(outboxEventPort, never()).reenfileirar(any(), any());
    }

    private Execucao execucaoEm(StatusExecucao status, FaseExecucao fase) {
        return Execucao.reconstitute(1L, UUID.randomUUID(), OS, CLIENTE, VEICULO, "desc",
                status, fase, null, PrioridadeExecucao.padrao(), MECANICO, null, null,
                AGORA, null, null, null, status == StatusExecucao.FINALIZACAO_SOLICITADA
                        || status == StatusExecucao.FALHA_FINALIZACAO ? AGORA : null,
                null, null, null, 0L);
    }
}
