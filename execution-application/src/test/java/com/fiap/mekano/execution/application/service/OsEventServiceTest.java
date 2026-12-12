package com.fiap.mekano.execution.application.service;

import com.fiap.mekano.execution.domain.event.EventoDesconhecido;
import com.fiap.mekano.execution.domain.event.OrdemDeServicoCriadaEvento;
import com.fiap.mekano.execution.domain.event.OsCanceladaEvento;
import com.fiap.mekano.execution.domain.event.OsExecucaoIniciadaEvento;
import com.fiap.mekano.execution.domain.event.OsFinalizadaEvento;
import com.fiap.mekano.execution.domain.event.OsTransitionedEvento;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.ExecucaoEvento;
import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.model.TipoEventoExecucao;
import com.fiap.mekano.execution.domain.port.in.ExecucaoUseCase;
import com.fiap.mekano.execution.domain.port.in.ResultadoProcessamento;
import com.fiap.mekano.execution.domain.port.out.ExecucaoEventoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.ExecucaoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.ProcessedEventPort;
import com.fiap.mekano.execution.domain.port.out.RelogioPort;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OsEventServiceTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 12, 10, 0);
    private static final UUID OS = UUID.fromString("77777777-7777-7777-7777-777777777777");
    private static final UUID CLIENTE = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID VEICULO = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID MECANICO = UUID.fromString("99999999-9999-9999-9999-999999999999");
    private static final UUID EVENTO = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    @Mock
    private ExecucaoUseCase execucaoUseCase;
    @Mock
    private ExecucaoRepositoryPort execucaoRepository;
    @Mock
    private ExecucaoEventoRepositoryPort eventoRepository;
    @Mock
    private ProcessedEventPort processedEventPort;
    @Mock
    private RelogioPort relogio;

    private OsEventService service;

    @BeforeEach
    void setUp() {
        service = new OsEventService(execucaoUseCase, execucaoRepository, eventoRepository,
                processedEventPort, relogio);
    }

    @Test
    void deveIgnorarEventoDuplicado() {
        when(processedEventPort.jaProcessado(EVENTO)).thenReturn(true);

        ResultadoProcessamento resultado = service.processar(eventoAdmissao(EVENTO));

        assertThat(resultado).isEqualTo(ResultadoProcessamento.DUPLICADO);
        verifyNoInteractions(execucaoRepository, eventoRepository);
        verify(processedEventPort, never()).registrar(any(), anyString());
    }

    @Test
    void deveMarcarEventoDesconhecidoComoProcessado() {
        when(processedEventPort.jaProcessado(EVENTO)).thenReturn(false);

        ResultadoProcessamento resultado = service.processar(
                new EventoDesconhecido(EVENTO, OS, "EventoInexistente", AGORA));

        assertThat(resultado).isEqualTo(ResultadoProcessamento.IGNORADO);
        verify(processedEventPort).registrar(EVENTO, "EventoInexistente");
        verifyNoInteractions(execucaoRepository, eventoRepository);
    }

    @Test
    void deveAdmitirOrdemDeServicoCriada() {
        when(processedEventPort.jaProcessado(EVENTO)).thenReturn(false);

        ResultadoProcessamento resultado = service.processar(eventoAdmissao(EVENTO));

        assertThat(resultado).isEqualTo(ResultadoProcessamento.PROCESSADO);
        verify(execucaoUseCase).admitir(any());
        verify(processedEventPort).registrar(EVENTO, OrdemDeServicoCriadaEvento.TIPO);
    }

    @Test
    void deveReconciliarStatusVindoDoOs() {
        Execucao execucao = execucaoEm(StatusExecucao.AGUARDANDO_DIAGNOSTICO, FaseExecucao.DIAGNOSTICO);
        when(processedEventPort.jaProcessado(EVENTO)).thenReturn(false);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(execucao));

        ResultadoProcessamento resultado = service.processar(new OsTransitionedEvento(
                EVENTO, OS, "RECEBIDA", "EM_DIAGNOSTICO", "início", AGORA));

        assertThat(resultado).isEqualTo(ResultadoProcessamento.PROCESSADO);
        ArgumentCaptor<Execucao> capturada = ArgumentCaptor.forClass(Execucao.class);
        verify(execucaoRepository).salvar(capturada.capture());
        assertThat(capturada.getValue().getStatus()).isEqualTo(StatusExecucao.EM_DIAGNOSTICO);
        verify(eventoRepository).salvar(any(ExecucaoEvento.class));
    }

    @Test
    void deveIgnorarStatusDoOsDesconhecido() {
        when(processedEventPort.jaProcessado(EVENTO)).thenReturn(false);

        ResultadoProcessamento resultado = service.processar(new OsTransitionedEvento(
                EVENTO, OS, "FINALIZADA", "ENTREGUE", null, AGORA));

        assertThat(resultado).isEqualTo(ResultadoProcessamento.IGNORADO);
        verifyNoInteractions(execucaoRepository, eventoRepository);
        verify(processedEventPort).registrar(EVENTO, OsTransitionedEvento.TIPO);
    }

    @Test
    void deveIgnorarTransicaoDeOsSemExecucaoLocal() {
        when(processedEventPort.jaProcessado(EVENTO)).thenReturn(false);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.empty());

        ResultadoProcessamento resultado = service.processar(new OsTransitionedEvento(
                EVENTO, OS, "RECEBIDA", "EM_DIAGNOSTICO", null, AGORA));

        assertThat(resultado).isEqualTo(ResultadoProcessamento.IGNORADO);
        verify(execucaoRepository, never()).salvar(any());
    }

    @Test
    void deveConfirmarExecucaoIniciadaComMecanico() {
        Execucao execucao = execucaoEm(StatusExecucao.AGUARDANDO_REPARO, FaseExecucao.REPARO);
        when(processedEventPort.jaProcessado(EVENTO)).thenReturn(false);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(execucao));

        ResultadoProcessamento resultado = service.processar(new OsExecucaoIniciadaEvento(
                EVENTO, OS, MECANICO, "início do reparo", AGORA));

        assertThat(resultado).isEqualTo(ResultadoProcessamento.PROCESSADO);
        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.EM_REPARO);
        assertThat(execucao.getMecanicoUuid()).isEqualTo(MECANICO);
        verify(eventoRepository).salvar(any(ExecucaoEvento.class));
    }

    @Test
    void deveConfirmarFinalizacao() {
        Execucao execucao = execucaoEm(StatusExecucao.FINALIZACAO_SOLICITADA, FaseExecucao.ENCERRAMENTO);
        when(processedEventPort.jaProcessado(EVENTO)).thenReturn(false);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(execucao));

        ResultadoProcessamento resultado = service.processar(new OsFinalizadaEvento(
                EVENTO, OS, CLIENTE, UUID.randomUUID(), null, AGORA));

        assertThat(resultado).isEqualTo(ResultadoProcessamento.PROCESSADO);
        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.FINALIZADA);
        verify(eventoRepository).salvar(any(ExecucaoEvento.class));
    }

    @Test
    void deveCancelarExecucao() {
        Execucao execucao = execucaoEm(StatusExecucao.EM_REPARO, FaseExecucao.REPARO);
        when(processedEventPort.jaProcessado(EVENTO)).thenReturn(false);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(execucao));

        ResultadoProcessamento resultado = service.processar(new OsCanceladaEvento(
                EVENTO, OS, "Cliente desistiu", AGORA));

        assertThat(resultado).isEqualTo(ResultadoProcessamento.PROCESSADO);
        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.CANCELADA);
        ArgumentCaptor<ExecucaoEvento> evento = ArgumentCaptor.forClass(ExecucaoEvento.class);
        verify(eventoRepository).salvar(evento.capture());
        assertThat(evento.getValue().getTipoEvento()).isEqualTo(TipoEventoExecucao.EXECUCAO_CANCELADA);
    }

    @Test
    void deveRegistrarEventoProcessadoNaMesmaTransacao() {
        when(processedEventPort.jaProcessado(EVENTO)).thenReturn(false);

        service.processar(new EventoDesconhecido(EVENTO, OS, "Outro", AGORA));

        verify(processedEventPort).registrar(eq(EVENTO), eq("Outro"));
    }

    private OrdemDeServicoCriadaEvento eventoAdmissao(UUID eventId) {
        return new OrdemDeServicoCriadaEvento(eventId, OS, CLIENTE, VEICULO, "Ruído ao frear", AGORA);
    }

    private Execucao execucaoEm(StatusExecucao status, FaseExecucao fase) {
        return Execucao.reconstitute(1L, UUID.randomUUID(), OS, CLIENTE, VEICULO, "desc",
                status, fase, null, PrioridadeExecucao.padrao(), null, null, null,
                AGORA, null, null, null, null, null, null, null, 0L);
    }
}
