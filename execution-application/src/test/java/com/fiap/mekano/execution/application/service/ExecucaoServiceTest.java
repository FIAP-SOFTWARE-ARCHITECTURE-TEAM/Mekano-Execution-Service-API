package com.fiap.mekano.execution.application.service;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.model.StatusOutboxEvent;
import com.fiap.mekano.execution.domain.model.TipoEventoExecucao;
import com.fiap.mekano.execution.domain.port.in.command.AdmitirExecucaoCommand;
import com.fiap.mekano.execution.domain.port.in.command.AlterarPrioridadeCommand;
import com.fiap.mekano.execution.domain.port.in.command.AtribuirMecanicoCommand;
import com.fiap.mekano.execution.domain.port.in.command.FinalizarDiagnosticoCommand;
import com.fiap.mekano.execution.domain.port.in.command.FinalizarExecucaoCommand;
import com.fiap.mekano.execution.domain.port.in.command.IniciarDiagnosticoCommand;
import com.fiap.mekano.execution.domain.port.in.command.IniciarReparoCommand;
import com.fiap.mekano.execution.domain.port.in.command.PausarExecucaoCommand;
import com.fiap.mekano.execution.domain.port.in.command.ReprocessarFinalizacaoCommand;
import com.fiap.mekano.execution.domain.port.in.command.RetomarExecucaoCommand;
import com.fiap.mekano.execution.domain.port.in.command.SimularAprovacaoCommand;
import com.fiap.mekano.execution.domain.port.in.query.FiltroExecucao;
import com.fiap.mekano.execution.domain.port.in.query.ResultadoAdmissao;
import com.fiap.mekano.execution.domain.port.in.query.ResultadoFinalizacao;
import com.fiap.mekano.execution.domain.port.out.OsClientPort;
import com.fiap.mekano.execution.domain.valueobject.ItemDiagnostico;
import com.fiap.mekano.execution.domain.valueobject.StatusOs;
import com.fiap.mekano.execution.domain.valueobject.TipoItemDiagnostico;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ExecucaoServiceTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 12, 10, 0);
    private static final UUID OS = UUID.fromString("77777777-7777-7777-7777-777777777777");
    private static final UUID CLIENTE = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID VEICULO = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID MECANICO = UUID.fromString("99999999-9999-9999-9999-999999999999");

    private MemoriaExecucao memoria;
    private OsClientPort os;
    private ExecucaoService service;

    @BeforeEach
    void setUp() {
        memoria = new MemoriaExecucao();
        os = mock(OsClientPort.class);
        service = criarServico(true);
    }

    private ExecucaoService criarServico(boolean simulacao) {
        return new ExecucaoService(memoria, memoria, memoria, () -> AGORA, os, memoria, simulacao);
    }

    private AdmitirExecucaoCommand comando(Integer prioridade) {
        return new AdmitirExecucaoCommand(OS, CLIENTE, VEICULO, "Ruído ao frear", prioridade, null);
    }

    private void levarAteAguardandoReparo() {
        service.admitir(comando(5));
        service.iniciarDiagnostico(new IniciarDiagnosticoCommand(OS, MECANICO, null));
        service.finalizarDiagnostico(new FinalizarDiagnosticoCommand(OS, "troca de pastilhas",
                List.of(new ItemDiagnostico(UUID.randomUUID(), TipoItemDiagnostico.PECA, 1)), null));
        service.simularAprovacao(new SimularAprovacaoCommand(OS, null));
    }

    @Test
    void deveAdmitirExecucaoNovaGravandoExecucaoEHistoricoAtomicamente() {
        ResultadoAdmissao resultado = service.admitir(comando(7));

        assertThat(resultado.criada()).isTrue();
        assertThat(resultado.execucao().getStatus()).isEqualTo(StatusExecucao.AGUARDANDO_DIAGNOSTICO);
        assertThat(resultado.execucao().getPrioridade().getValor()).isEqualTo(7);
        assertThat(memoria.gravacoes).isEqualTo(1);
        assertThat(memoria.historico).singleElement()
                .satisfies(e -> assertThat(e.getTipoEvento()).isEqualTo(TipoEventoExecucao.EXECUCAO_ADMITIDA));
    }

    @Test
    void deveUsarPrioridadePadraoQuandoNaoInformada() {
        assertThat(service.admitir(comando(null)).execucao().getPrioridade().getValor()).isEqualTo(5);
    }

    @Test
    void deveSerIdempotenteQuandoDadosSaoIguais() {
        service.admitir(comando(5));

        ResultadoAdmissao segundo = service.admitir(comando(5));

        assertThat(segundo.criada()).isFalse();
        assertThat(memoria.gravacoes).isEqualTo(1);
    }

    @Test
    void deveRetornarConflitoQuandoDadosDivergem() {
        service.admitir(comando(5));
        AdmitirExecucaoCommand divergente = new AdmitirExecucaoCommand(OS, CLIENTE, VEICULO, "Outro", null, null);

        assertThatThrownBy(() -> service.admitir(divergente))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(409);
    }

    @Test
    void deveAlterarPrioridadeEAtribuirMecanicoNaFila() {
        service.admitir(comando(5));

        Execucao alterada = service.alterarPrioridade(new AlterarPrioridadeCommand(OS, 9, "urgente"));
        Execucao atribuida = service.atribuirMecanico(new AtribuirMecanicoCommand(OS, MECANICO, null));

        assertThat(alterada.getPrioridade().getValor()).isEqualTo(9);
        assertThat(atribuida.getMecanicoUuid()).isEqualTo(MECANICO);
        assertThat(memoria.execucoes.get(OS).getVersion()).isEqualTo(2L);
    }

    @Test
    void deveRejeitarPrioridadeForaDe0a9ComErro400() {
        service.admitir(comando(5));

        assertThatThrownBy(() -> service.alterarPrioridade(new AlterarPrioridadeCommand(OS, 10, null)))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(400);
        assertThatThrownBy(() -> service.alterarPrioridade(new AlterarPrioridadeCommand(OS, -1, null)))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(400);
    }

    @Test
    void deveRetornar404AoAlterarPrioridadeDeOsForaDaFila() {
        levarAteAguardandoReparo();
        service.iniciarReparo(new IniciarReparoCommand(OS, MECANICO, null));
        service.finalizar(new FinalizarExecucaoCommand(OS, null));

        assertThatThrownBy(() -> service.alterarPrioridade(new AlterarPrioridadeCommand(OS, 1, null)))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(404);
    }

    @Test
    void deveConduzirDiagnosticoAteAprovacaoSimulada() {
        levarAteAguardandoReparo();

        Execucao execucao = memoria.execucoes.get(OS);
        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.AGUARDANDO_REPARO);
        verify(os).iniciarDiagnostico(OS);
        verify(os).finalizarDiagnostico(any(), anyString(), any());
    }

    @Test
    void deveBloquearSimulacaoForaDeDevComErro403() {
        ExecucaoService producao = criarServico(false);
        producao.admitir(comando(5));

        assertThatThrownBy(() -> producao.simularAprovacao(new SimularAprovacaoCommand(OS, null)))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(403);
    }

    @Test
    void deveReconciliarConflitoDoOsQuandoJaEstaNoStatusEsperado() {
        service.admitir(comando(5));
        doThrow(AppException.transicaoInvalida("já iniciado")).when(os).iniciarDiagnostico(OS);
        when(os.consultarStatus(OS)).thenReturn(new StatusOs(OS, "EM_DIAGNOSTICO"));

        Execucao execucao = service.iniciarDiagnostico(new IniciarDiagnosticoCommand(OS, MECANICO, null));

        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.EM_DIAGNOSTICO);
    }

    @Test
    void naoDeveAlterarEstadoQuandoOsRecusaATransicao() {
        service.admitir(comando(5));
        doThrow(AppException.transicaoInvalida("recusada")).when(os).iniciarDiagnostico(OS);
        when(os.consultarStatus(OS)).thenReturn(new StatusOs(OS, "ABERTA"));

        assertThatThrownBy(() -> service.iniciarDiagnostico(new IniciarDiagnosticoCommand(OS, MECANICO, null)))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(409);
        assertThat(memoria.execucoes.get(OS).getStatus()).isEqualTo(StatusExecucao.AGUARDANDO_DIAGNOSTICO);
    }

    @Test
    void deveManterEstadoQuandoOsEstaIndisponivel() {
        service.admitir(comando(5));
        doThrow(AppException.indisponivel("fora")).when(os).iniciarDiagnostico(OS);

        assertThatThrownBy(() -> service.iniciarDiagnostico(new IniciarDiagnosticoCommand(OS, MECANICO, null)))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(503);
        assertThat(memoria.execucoes.get(OS).getStatus()).isEqualTo(StatusExecucao.AGUARDANDO_DIAGNOSTICO);
    }

    @Test
    void deveIniciarReparoExigindoMecanico() {
        levarAteAguardandoReparo();

        assertThatThrownBy(() -> service.iniciarReparo(new IniciarReparoCommand(OS, null, null)))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(400);

        Execucao execucao = service.iniciarReparo(new IniciarReparoCommand(OS, MECANICO, "vai"));
        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.EM_REPARO);
        verify(os).iniciarExecucao(OS, MECANICO, "vai");
    }

    @Test
    void devePausarERetomarEResponder409AoPausarDuasVezes() {
        levarAteAguardandoReparo();
        service.iniciarReparo(new IniciarReparoCommand(OS, MECANICO, null));

        Execucao pausada = service.pausar(new PausarExecucaoCommand(OS, "peça"));
        assertThat(pausada.getStatus()).isEqualTo(StatusExecucao.PAUSADA);
        assertThatThrownBy(() -> service.pausar(new PausarExecucaoCommand(OS, "outra")))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(409);

        assertThat(service.retomar(new RetomarExecucaoCommand(OS, null)).getStatus())
                .isEqualTo(StatusExecucao.EM_REPARO);
    }

    @Test
    void deveFinalizarGravandoEventoNoOutboxNaMesmaTransacao() {
        levarAteAguardandoReparo();
        service.iniciarReparo(new IniciarReparoCommand(OS, MECANICO, null));
        int antes = memoria.gravacoes;

        ResultadoFinalizacao resultado = service.finalizar(new FinalizarExecucaoCommand(OS, "ok"));

        assertThat(memoria.gravacoes).isEqualTo(antes + 1);
        assertThat(resultado.execucao().getStatus()).isEqualTo(StatusExecucao.FINALIZACAO_SOLICITADA);
        assertThat(resultado.execucao().estaNaFila()).isFalse();
        assertThat(memoria.outbox).containsKey(resultado.eventId());
        var saida = memoria.outbox.get(resultado.eventId());
        assertThat(saida.eventType()).isEqualTo("ExecucaoFinalizada");
        assertThat(saida.status()).isEqualTo(StatusOutboxEvent.PENDING);
        assertThat(saida.aggregateId()).isEqualTo(OS);
        assertThat(saida.payload()).contains("\"eventId\":\"" + resultado.eventId() + "\"",
                "\"osUuid\":\"" + OS + "\"", "\"version\":\"1.0\"");
    }

    @Test
    void naoDeveFinalizarForaDeEmReparo() {
        service.admitir(comando(5));

        assertThatThrownBy(() -> service.finalizar(new FinalizarExecucaoCommand(OS, null)))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(409);
        assertThat(memoria.outbox).isEmpty();
    }

    @Test
    void deveReprocessarFinalizacaoComOMesmoEventId() {
        levarAteAguardandoReparo();
        service.iniciarReparo(new IniciarReparoCommand(OS, MECANICO, null));
        UUID eventId = service.finalizar(new FinalizarExecucaoCommand(OS, null)).eventId();
        memoria.execucoes.get(OS).marcarFalhaFinalizacao("timeout", AGORA);
        memoria.registrarFalha(eventId, "falha", 1, AGORA);
        assertThat(memoria.outbox.get(eventId).status()).isEqualTo(StatusOutboxEvent.FAILED);
        persistirDireto(memoria.execucoes.get(OS));

        ResultadoFinalizacao reprocesso = service.reprocessarFinalizacao(new ReprocessarFinalizacaoCommand(OS, null));

        assertThat(reprocesso.eventId()).isEqualTo(eventId);
        assertThat(memoria.outbox).hasSize(1);
        assertThat(memoria.outbox.get(eventId).status()).isEqualTo(StatusOutboxEvent.PENDING);
        assertThat(memoria.execucoes.get(OS).getStatus()).isEqualTo(StatusExecucao.FINALIZACAO_SOLICITADA);
    }

    @Test
    void naoDeveReprocessarFinalizacaoForaDeFalha() {
        levarAteAguardandoReparo();
        service.iniciarReparo(new IniciarReparoCommand(OS, MECANICO, null));

        assertThatThrownBy(() -> service.reprocessarFinalizacao(new ReprocessarFinalizacaoCommand(OS, null)))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(409);
    }

    @Test
    void naoDeveAlterarEstadoQuandoReprocessarDeFinalizacaoSolicitada() {
        levarAteAguardandoReparo();
        service.iniciarReparo(new IniciarReparoCommand(OS, MECANICO, null));
        UUID eventId = service.finalizar(new FinalizarExecucaoCommand(OS, null)).eventId();
        int gravacoes = memoria.gravacoes;

        ResultadoFinalizacao reprocesso = service.reprocessarFinalizacao(new ReprocessarFinalizacaoCommand(OS, null));

        assertThat(reprocesso.eventId()).isEqualTo(eventId);
        assertThat(memoria.gravacoes).isEqualTo(gravacoes + 1);
        assertThat(memoria.outbox.get(eventId).status()).isEqualTo(StatusOutboxEvent.PENDING);
    }

    @Test
    void deveReenfileirarNaMesmaGravacaoDaExecucao() {
        levarAteAguardandoReparo();
        service.iniciarReparo(new IniciarReparoCommand(OS, MECANICO, null));
        UUID eventId = service.finalizar(new FinalizarExecucaoCommand(OS, null)).eventId();
        memoria.execucoes.get(OS).marcarFalhaFinalizacao("timeout", AGORA);
        memoria.registrarFalha(eventId, "falha", 1, AGORA);
        persistirDireto(memoria.execucoes.get(OS));
        int gravacoes = memoria.gravacoes;
        int historicoAntes = memoria.historico.size();

        service.reprocessarFinalizacao(new ReprocessarFinalizacaoCommand(OS, null));

        assertThat(memoria.gravacoes).isEqualTo(gravacoes + 1);
        assertThat(memoria.historico).hasSize(historicoAntes + 1);
        assertThat(memoria.outbox.get(eventId).status()).isEqualTo(StatusOutboxEvent.PENDING);
    }

    @Test
    void naoDeveAlterarExecucaoNemOutboxQuandoGravacaoDoReprocessamentoFalha() {
        levarAteAguardandoReparo();
        service.iniciarReparo(new IniciarReparoCommand(OS, MECANICO, null));
        UUID eventId = service.finalizar(new FinalizarExecucaoCommand(OS, null)).eventId();
        memoria.execucoes.get(OS).marcarFalhaFinalizacao("timeout", AGORA);
        memoria.registrarFalha(eventId, "falha", 1, AGORA);
        persistirDireto(memoria.execucoes.get(OS));
        memoria.falhaNaProximaGravacao = AppException.concorrencia("conflito");

        assertThatThrownBy(() -> service.reprocessarFinalizacao(new ReprocessarFinalizacaoCommand(OS, null)))
                .isInstanceOf(AppException.class);

        assertThat(memoria.outbox.get(eventId).status()).isEqualTo(StatusOutboxEvent.FAILED);
    }

    @Test
    void deveRetornar404ParaOsDesconhecidaEListarEHistorico() {
        assertThatThrownBy(() -> service.consultar(OS))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(404);

        service.admitir(comando(5));
        assertThat(service.consultar(OS).getOsUuid()).isEqualTo(OS);
        assertThat(service.listar(new FiltroExecucao(null, null, null, 0, 10)).content()).hasSize(1);
        assertThat(service.historico(OS, 0, 10).content()).hasSize(1);
        verify(os, never()).iniciarDiagnostico(any());
    }

    @Test
    void deveRetornar409AoGravarComVersaoDesatualizada() {
        service.admitir(comando(5));
        Execucao desatualizada = memoria.execucoes.get(OS);
        persistirDireto(desatualizada);

        // outra instância ainda na versão antiga
        Execucao antiga = Execucao.reconstitute(desatualizada.getUuid(), OS, CLIENTE, VEICULO, "Ruído ao frear",
                desatualizada.getStatus(), desatualizada.getFase(), null, desatualizada.getPrioridade(), null, null,
                null, desatualizada.getEntrouEm(), null, null, null, null, null, null, null, AGORA, true, null, 0L);
        antiga.alterarPrioridade(com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao.de(1), null, AGORA);

        assertThatThrownBy(() -> memoria.gravar(com.fiap.mekano.execution.domain.port.out.MudancaExecucao
                .comando(antiga, List.of(), List.of(), AGORA)))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(409);
    }

    private void persistirDireto(Execucao execucao) {
        memoria.gravar(com.fiap.mekano.execution.domain.port.out.MudancaExecucao
                .comando(execucao, List.of(), List.of(), AGORA));
    }
}
