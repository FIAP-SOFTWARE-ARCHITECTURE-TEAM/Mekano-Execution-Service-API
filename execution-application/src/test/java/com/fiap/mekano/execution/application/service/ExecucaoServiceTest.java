package com.fiap.mekano.execution.application.service;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.ExecucaoEvento;
import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.OrigemEvento;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.model.TipoEventoExecucao;
import com.fiap.mekano.execution.domain.port.in.command.AdmitirExecucaoCommand;
import com.fiap.mekano.execution.domain.port.in.command.AlterarPrioridadeCommand;
import com.fiap.mekano.execution.domain.port.in.command.AtribuirMecanicoCommand;
import com.fiap.mekano.execution.domain.port.in.command.FinalizarDiagnosticoCommand;
import com.fiap.mekano.execution.domain.port.in.command.IniciarDiagnosticoCommand;
import com.fiap.mekano.execution.domain.port.in.command.SimularAprovacaoCommand;
import com.fiap.mekano.execution.domain.port.in.query.ResultadoAdmissao;
import com.fiap.mekano.execution.domain.port.out.ExecucaoEventoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.ExecucaoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.OsClientPort;
import com.fiap.mekano.execution.domain.port.out.OutboxEventPort;
import com.fiap.mekano.execution.domain.port.out.RelogioPort;
import com.fiap.mekano.execution.domain.valueobject.ItemDiagnostico;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;
import com.fiap.mekano.execution.domain.valueobject.StatusOs;
import com.fiap.mekano.execution.domain.valueobject.TipoItemDiagnostico;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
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
class ExecucaoServiceTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 12, 10, 0);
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
    void deveAdmitirExecucaoNovaEGravarEvento() {
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.empty());
        when(relogio.agora()).thenReturn(AGORA);
        when(execucaoRepository.salvar(any())).thenAnswer(invocation -> invocation.getArgument(0));

        ResultadoAdmissao resultado = service.admitir(comando(5));

        assertThat(resultado.criada()).isTrue();
        assertThat(resultado.execucao().getStatus()).isEqualTo(StatusExecucao.AGUARDANDO_DIAGNOSTICO);
        assertThat(resultado.execucao().getPrioridade().getValor()).isEqualTo(5);

        ArgumentCaptor<ExecucaoEvento> evento = ArgumentCaptor.forClass(ExecucaoEvento.class);
        verify(eventoRepository).salvar(evento.capture());
        assertThat(evento.getValue().getTipoEvento()).isEqualTo(TipoEventoExecucao.EXECUCAO_ADMITIDA);
        assertThat(evento.getValue().getOrigem()).isEqualTo(OrigemEvento.COMANDO_API);
    }

    @Test
    void deveSerIdempotenteQuandoDadosSaoIguais() {
        Execucao existente = Execucao.criar(OS, CLIENTE, VEICULO, "Ruído ao frear", null, AGORA);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(existente));

        ResultadoAdmissao resultado = service.admitir(comando(5));

        assertThat(resultado.criada()).isFalse();
        assertThat(resultado.execucao()).isSameAs(existente);
        verify(execucaoRepository, never()).salvar(any());
        verifyNoInteractions(eventoRepository);
    }

    @Test
    void deveRetornarConflitoQuandoDadosDiverge() {
        Execucao existente = Execucao.criar(OS, CLIENTE, VEICULO, "Ruído ao frear", null, AGORA);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(existente));

        AdmitirExecucaoCommand divergente = new AdmitirExecucaoCommand(OS, CLIENTE, VEICULO,
                "Outro problema", null, null);

        assertThatThrownBy(() -> service.admitir(divergente))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(409);
    }

    @Test
    void deveUsarPrioridadePadraoQuandoNaoInformada() {
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.empty());
        when(relogio.agora()).thenReturn(AGORA);
        when(execucaoRepository.salvar(any())).thenAnswer(invocation -> invocation.getArgument(0));

        ResultadoAdmissao resultado = service.admitir(comando(null));

        assertThat(resultado.execucao().getPrioridade().getValor()).isEqualTo(PrioridadeExecucao.PADRAO);
    }

    @Test
    void deveFalharAoConsultarExecucaoInexistente() {
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.consultar(OS))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(404);
    }

    @Test
    void deveAlterarPrioridadeEGravarHistorico() {
        Execucao existente = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(existente));
        when(relogio.agora()).thenReturn(AGORA);
        when(execucaoRepository.salvar(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Execucao atualizada = service.alterarPrioridade(new AlterarPrioridadeCommand(OS, 1, "urgente"));

        assertThat(atualizada.getPrioridade().getValor()).isEqualTo(1);
        verify(eventoRepository).salvar(any(ExecucaoEvento.class));
    }

    @Test
    void deveRejeitarPrioridadeForaDaFila() {
        Execucao emReparo = Execucao.reconstitute(1L, UUID.randomUUID(), OS, CLIENTE, VEICULO, "desc",
                StatusExecucao.EM_REPARO, com.fiap.mekano.execution.domain.model.FaseExecucao.REPARO,
                null, PrioridadeExecucao.padrao(), null, null, null, AGORA, AGORA, AGORA, AGORA,
                null, null, null, null, 0L);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(emReparo));

        assertThatThrownBy(() -> service.alterarPrioridade(new AlterarPrioridadeCommand(OS, 1, null)))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(422);
    }

    @Test
    void deveAtribuirMecanico() {
        Execucao existente = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(existente));
        when(relogio.agora()).thenReturn(AGORA);
        when(execucaoRepository.salvar(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Execucao atualizada = service.atribuirMecanico(
                new AtribuirMecanicoCommand(OS, MECANICO, "atribuído"));

        assertThat(atualizada.getMecanicoUuid()).isEqualTo(MECANICO);
        verify(eventoRepository).salvar(any(ExecucaoEvento.class));
    }

    @Test
    void deveIniciarDiagnosticoChamandoOsEGravandoHistorico() {
        Execucao existente = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(existente));
        when(relogio.agora()).thenReturn(AGORA);
        when(execucaoRepository.salvar(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Execucao atualizada = service.iniciarDiagnostico(
                new IniciarDiagnosticoCommand(OS, MECANICO, "Início do diagnóstico"));

        assertThat(atualizada.getStatus()).isEqualTo(StatusExecucao.EM_DIAGNOSTICO);
        assertThat(atualizada.getMecanicoUuid()).isEqualTo(MECANICO);
        assertThat(atualizada.getDiagnosticoIniciadoEm()).isEqualTo(AGORA);

        verify(osClientPort).iniciarDiagnostico(OS);
        ArgumentCaptor<ExecucaoEvento> evento = ArgumentCaptor.forClass(ExecucaoEvento.class);
        verify(eventoRepository).salvar(evento.capture());
        assertThat(evento.getValue().getTipoEvento()).isEqualTo(TipoEventoExecucao.DIAGNOSTICO_INICIADO);
    }

    @Test
    void deveConsiderarIdempotenteQuandoOsJaEstaEmDiagnostico() {
        Execucao existente = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(existente));
        when(relogio.agora()).thenReturn(AGORA);
        when(execucaoRepository.salvar(any())).thenAnswer(invocation -> invocation.getArgument(0));
        doThrow(AppException.transicaoInvalida("recusado"))
                .when(osClientPort).iniciarDiagnostico(OS);
        when(osClientPort.consultarStatus(OS)).thenReturn(new StatusOs(OS, "EM_DIAGNOSTICO"));

        Execucao atualizada = service.iniciarDiagnostico(
                new IniciarDiagnosticoCommand(OS, null, null));

        assertThat(atualizada.getStatus()).isEqualTo(StatusExecucao.EM_DIAGNOSTICO);
        verify(osClientPort).consultarStatus(OS);
    }

    @Test
    void deveFalharQuandoOsRecusaInicioESegueEmOutroStatus() {
        Execucao existente = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(existente));
        doThrow(AppException.transicaoInvalida("recusado"))
                .when(osClientPort).iniciarDiagnostico(OS);
        when(osClientPort.consultarStatus(OS)).thenReturn(new StatusOs(OS, "RECEBIDA"));

        assertThatThrownBy(() -> service.iniciarDiagnostico(
                new IniciarDiagnosticoCommand(OS, null, null)))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(422);

        assertThat(existente.getStatus()).isEqualTo(StatusExecucao.AGUARDANDO_DIAGNOSTICO);
        verify(execucaoRepository, never()).salvar(any());
    }

    @Test
    void naoDeveAlterarEstadoQuandoOsEstaIndisponivel() {
        Execucao existente = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(existente));
        doThrow(AppException.indisponivel("fora"))
                .when(osClientPort).iniciarDiagnostico(OS);

        assertThatThrownBy(() -> service.iniciarDiagnostico(
                new IniciarDiagnosticoCommand(OS, null, null)))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(503);

        assertThat(existente.getStatus()).isEqualTo(StatusExecucao.AGUARDANDO_DIAGNOSTICO);
        verify(execucaoRepository, never()).salvar(any());
        verifyNoInteractions(eventoRepository);
    }

    @Test
    void deveFinalizarDiagnosticoPersistindoDescricaoEItens() {
        Execucao emDiagnostico = emDiagnostico();
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(emDiagnostico));
        when(relogio.agora()).thenReturn(AGORA);
        when(execucaoRepository.salvar(any())).thenAnswer(invocation -> invocation.getArgument(0));
        ItemDiagnostico item = new ItemDiagnostico(
                UUID.fromString("55555555-5555-5555-5555-555555555555"),
                TipoItemDiagnostico.PECA, 4);

        Execucao atualizada = service.finalizarDiagnostico(new FinalizarDiagnosticoCommand(
                OS, "Pastilhas gastas", List.of(item), "fim do diagnóstico"));

        assertThat(atualizada.getStatus()).isEqualTo(StatusExecucao.AGUARDANDO_APROVACAO);
        assertThat(atualizada.getDiagnosticoFinalizadoEm()).isEqualTo(AGORA);
        verify(osClientPort).finalizarDiagnostico(OS, "Pastilhas gastas", List.of(item));

        ArgumentCaptor<ExecucaoEvento> evento = ArgumentCaptor.forClass(ExecucaoEvento.class);
        verify(eventoRepository).salvar(evento.capture());
        assertThat(evento.getValue().getTipoEvento()).isEqualTo(TipoEventoExecucao.DIAGNOSTICO_FINALIZADO);
        assertThat(evento.getValue().getPayload())
                .contains("Pastilhas gastas", "55555555-5555-5555-5555-555555555555", "\"quantidade\":4");
    }

    @Test
    void deveRejeitarFinalizacaoForaDeEmDiagnosticoSemChamarOs() {
        Execucao naFila = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(naFila));

        assertThatThrownBy(() -> service.finalizarDiagnostico(new FinalizarDiagnosticoCommand(
                OS, "desc", List.of(), null)))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(422);

        verifyNoInteractions(osClientPort);
    }

    @Test
    void deveSimularAprovacaoQuandoHabilitada() {
        Execucao aguardando = emStatus(StatusExecucao.AGUARDANDO_APROVACAO);
        when(execucaoRepository.buscarPorOsUuid(OS)).thenReturn(Optional.of(aguardando));
        when(relogio.agora()).thenReturn(AGORA);
        when(execucaoRepository.salvar(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Execucao atualizada = service.simularAprovacao(new SimularAprovacaoCommand(OS, "simulada"));

        assertThat(atualizada.getStatus()).isEqualTo(StatusExecucao.AGUARDANDO_REPARO);
        verify(eventoRepository).salvar(any(ExecucaoEvento.class));
    }

    @Test
    void deveBloquearSimulacaoQuandoDesabilitada() {
        ExecucaoService bloqueado = new ExecucaoService(
                execucaoRepository, eventoRepository, relogio, osClientPort, outboxEventPort, false);

        assertThatThrownBy(() -> bloqueado.simularAprovacao(
                new SimularAprovacaoCommand(OS, "simulada")))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(403);

        verifyNoInteractions(execucaoRepository, eventoRepository, osClientPort);
    }

    private Execucao emDiagnostico() {
        return Execucao.reconstitute(1L, UUID.randomUUID(), OS, CLIENTE, VEICULO, "desc",
                StatusExecucao.EM_DIAGNOSTICO, FaseExecucao.DIAGNOSTICO, null,
                PrioridadeExecucao.padrao(), null, null, null, AGORA, AGORA, null, null,
                null, null, null, null, 0L);
    }

    private Execucao emStatus(StatusExecucao status) {
        return Execucao.reconstitute(1L, UUID.randomUUID(), OS, CLIENTE, VEICULO, "desc",
                status, FaseExecucao.DIAGNOSTICO, null,
                PrioridadeExecucao.padrao(), null, null, null, AGORA, null, null, null,
                null, null, null, null, 0L);
    }

    private AdmitirExecucaoCommand comando(Integer prioridade) {
        return new AdmitirExecucaoCommand(OS, CLIENTE, VEICULO, "Ruído ao frear", prioridade, null);
    }
}
