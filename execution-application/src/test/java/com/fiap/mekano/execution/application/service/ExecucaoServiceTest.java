package com.fiap.mekano.execution.application.service;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.ExecucaoEvento;
import com.fiap.mekano.execution.domain.model.OrigemEvento;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.model.TipoEventoExecucao;
import com.fiap.mekano.execution.domain.port.in.command.AdmitirExecucaoCommand;
import com.fiap.mekano.execution.domain.port.in.command.AlterarPrioridadeCommand;
import com.fiap.mekano.execution.domain.port.in.command.AtribuirMecanicoCommand;
import com.fiap.mekano.execution.domain.port.in.query.ResultadoAdmissao;
import com.fiap.mekano.execution.domain.port.out.ExecucaoEventoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.ExecucaoRepositoryPort;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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

    private ExecucaoService service;

    @BeforeEach
    void setUp() {
        service = new ExecucaoService(execucaoRepository, eventoRepository, relogio);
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

    private AdmitirExecucaoCommand comando(Integer prioridade) {
        return new AdmitirExecucaoCommand(OS, CLIENTE, VEICULO, "Ruído ao frear", prioridade, null);
    }
}
