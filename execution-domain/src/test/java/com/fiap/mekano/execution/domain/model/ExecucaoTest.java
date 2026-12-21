package com.fiap.mekano.execution.domain.model;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.valueobject.ItemDiagnostico;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;
import com.fiap.mekano.execution.domain.valueobject.TipoItemDiagnostico;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExecucaoTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 12, 10, 0);
    private static final UUID OS = UUID.fromString("77777777-7777-7777-7777-777777777777");
    private static final UUID CLIENTE = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID VEICULO = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID MECANICO = UUID.fromString("99999999-9999-9999-9999-999999999999");

    @Test
    void deveCriarExecucaoNaFilaComPrioridadePadrao() {
        Execucao execucao = Execucao.criar(OS, CLIENTE, VEICULO, "Ruído ao frear", null, AGORA);

        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.AGUARDANDO_DIAGNOSTICO);
        assertThat(execucao.getFase()).isEqualTo(FaseExecucao.DIAGNOSTICO);
        assertThat(execucao.getPrioridade()).isEqualTo(PrioridadeExecucao.padrao());
        assertThat(execucao.getEntrouEm()).isEqualTo(AGORA);
        assertThat(execucao.getUuid()).isNotNull();
        assertThat(execucao.estaNaFila()).isTrue();
    }

    @Test
    void deveRejeitarDescricaoVazia() {
        assertThatThrownBy(() -> Execucao.criar(OS, CLIENTE, VEICULO, "  ", null, AGORA))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("descricaoProblema");
    }

    @Test
    void deveRejeitarOsObrigatoria() {
        assertThatThrownBy(() -> Execucao.criar(null, CLIENTE, VEICULO, "desc", null, AGORA))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(400);
    }

    @Test
    void deveGerarEventoDeAdmissao() {
        Execucao execucao = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);

        ExecucaoEvento evento = execucao.eventoAdmissao(OrigemEvento.EVENTO_OS, "criada", AGORA);

        assertThat(evento.getTipoEvento()).isEqualTo(TipoEventoExecucao.EXECUCAO_ADMITIDA);
        assertThat(evento.getStatusAnterior()).isNull();
        assertThat(evento.getStatusNovo()).isEqualTo(StatusExecucao.AGUARDANDO_DIAGNOSTICO);
        assertThat(evento.getOrigem()).isEqualTo(OrigemEvento.EVENTO_OS);
        assertThat(evento.getOsUuid()).isEqualTo(OS);
        assertThat(evento.getExecucaoUuid()).isEqualTo(execucao.getUuid());
    }

    @Test
    void deveAlterarPrioridadeNaFila() {
        Execucao execucao = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);

        Optional<ExecucaoEvento> evento = execucao.alterarPrioridade(PrioridadeExecucao.de(1), "urgente", AGORA);

        assertThat(execucao.getPrioridade().getValor()).isEqualTo(1);
        assertThat(evento).isPresent();
        assertThat(evento.get().getTipoEvento()).isEqualTo(TipoEventoExecucao.PRIORIDADE_ALTERADA);
        assertThat(evento.get().getPayload()).contains("\"prioridadeAnterior\":5", "\"prioridadeNova\":1");
    }

    @Test
    void naoDeveGerarEventoQuandoPrioridadeNaoMuda() {
        Execucao execucao = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);

        assertThat(execucao.alterarPrioridade(PrioridadeExecucao.de(5), null, AGORA)).isEmpty();
    }

    @Test
    void naoDeveAlterarPrioridadeForaDaFila() {
        Execucao execucao = execucaoEm(StatusExecucao.FINALIZADA, FaseExecucao.ENCERRAMENTO);

        assertThatThrownBy(() -> execucao.alterarPrioridade(PrioridadeExecucao.de(1), null, AGORA))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(404);
    }

    @Test
    void deveAtribuirMecanicoNaFila() {
        Execucao execucao = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);

        Optional<ExecucaoEvento> evento = execucao.atribuirMecanico(MECANICO, "atribuído", AGORA);

        assertThat(execucao.getMecanicoUuid()).isEqualTo(MECANICO);
        assertThat(evento).isPresent();
        assertThat(evento.get().getTipoEvento()).isEqualTo(TipoEventoExecucao.MECANICO_ATRIBUIDO);
    }

    @Test
    void naoDeveAtribuirMecanicoNulo() {
        Execucao execucao = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);

        assertThatThrownBy(() -> execucao.atribuirMecanico(null, null, AGORA))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(400);
    }

    @Test
    void deveAplicarTransicaoValida() {
        Execucao execucao = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);

        Optional<ExecucaoEvento> evento = execucao.aplicarStatus(StatusExecucao.EM_DIAGNOSTICO,
                OrigemEvento.EVENTO_OS, null, AGORA);

        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.EM_DIAGNOSTICO);
        assertThat(execucao.getDiagnosticoIniciadoEm()).isEqualTo(AGORA);
        assertThat(evento).isPresent();
        assertThat(evento.get().getTipoEvento()).isEqualTo(TipoEventoExecucao.DIAGNOSTICO_INICIADO);
    }

    @Test
    void deveIgnorarTransicaoInvalida() {
        Execucao execucao = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);

        Optional<ExecucaoEvento> evento = execucao.aplicarStatus(StatusExecucao.FINALIZADA,
                OrigemEvento.EVENTO_OS, null, AGORA);

        assertThat(evento).isEmpty();
        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.AGUARDANDO_DIAGNOSTICO);
    }

    @Test
    void deveIgnorarStatusRepetido() {
        Execucao execucao = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);

        assertThat(execucao.aplicarStatus(StatusExecucao.AGUARDANDO_DIAGNOSTICO,
                OrigemEvento.EVENTO_OS, null, AGORA)).isEmpty();
    }

    @Test
    void devePercorrerFluxoAteEmReparo() {
        Execucao execucao = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);

        assertThat(execucao.aplicarStatus(StatusExecucao.EM_DIAGNOSTICO,
                OrigemEvento.EVENTO_OS, null, AGORA)).isPresent();
        assertThat(execucao.aplicarStatus(StatusExecucao.AGUARDANDO_APROVACAO,
                OrigemEvento.EVENTO_OS, null, AGORA)).isPresent();
        assertThat(execucao.aplicarStatus(StatusExecucao.AGUARDANDO_REPARO,
                OrigemEvento.EVENTO_OS, null, AGORA)).isPresent();

        assertThat(execucao.getFase()).isEqualTo(FaseExecucao.REPARO);
        assertThat(execucao.estaNaFila()).isTrue();

        Optional<ExecucaoEvento> evento = execucao.confirmarExecucaoIniciada(MECANICO,
                OrigemEvento.EVENTO_OS, "início", AGORA);

        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.EM_REPARO);
        assertThat(execucao.getMecanicoUuid()).isEqualTo(MECANICO);
        assertThat(execucao.getReparoIniciadoEm()).isEqualTo(AGORA);
        assertThat(evento).isPresent();
        assertThat(evento.get().getTipoEvento()).isEqualTo(TipoEventoExecucao.REPARO_INICIADO);
    }

    @Test
    void naoDeveRegredirEstadoTerminal() {
        Execucao finalizada = execucaoEm(StatusExecucao.FINALIZADA, FaseExecucao.ENCERRAMENTO);
        Execucao cancelada = execucaoEm(StatusExecucao.CANCELADA, FaseExecucao.DIAGNOSTICO);

        assertThat(finalizada.aplicarStatus(StatusExecucao.EM_REPARO, OrigemEvento.EVENTO_OS, null, AGORA))
                .isEmpty();
        assertThat(finalizada.cancelar("motivo", OrigemEvento.EVENTO_OS, AGORA)).isEmpty();
        assertThat(cancelada.aplicarStatus(StatusExecucao.EM_DIAGNOSTICO, OrigemEvento.EVENTO_OS, null, AGORA))
                .isEmpty();
        assertThat(finalizada.getStatus()).isEqualTo(StatusExecucao.FINALIZADA);
        assertThat(cancelada.getStatus()).isEqualTo(StatusExecucao.CANCELADA);
    }

    @Test
    void deveCancelarExecucaoNaoTerminal() {
        Execucao execucao = execucaoEm(StatusExecucao.EM_REPARO, FaseExecucao.REPARO);

        Optional<ExecucaoEvento> evento = execucao.cancelar("Cliente desistiu", OrigemEvento.EVENTO_OS, AGORA);

        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.CANCELADA);
        assertThat(execucao.getCanceladaEm()).isEqualTo(AGORA);
        assertThat(execucao.getMotivoCancelamento()).isEqualTo("Cliente desistiu");
        assertThat(evento).isPresent();
        assertThat(evento.get().getTipoEvento()).isEqualTo(TipoEventoExecucao.EXECUCAO_CANCELADA);
        assertThat(execucao.estaNaFila()).isFalse();
    }

    @Test
    void deveFinalizarSomenteAposSolicitacao() {
        Execucao emReparo = execucaoEm(StatusExecucao.EM_REPARO, FaseExecucao.REPARO);
        Execucao solicitada = execucaoEm(StatusExecucao.FINALIZACAO_SOLICITADA, FaseExecucao.ENCERRAMENTO);

        assertThat(emReparo.finalizar(OrigemEvento.EVENTO_OS, null, AGORA)).isEmpty();
        assertThat(solicitada.finalizar(OrigemEvento.EVENTO_OS, "ok", AGORA)).isPresent();
        assertThat(solicitada.getStatus()).isEqualTo(StatusExecucao.FINALIZADA);
        assertThat(solicitada.getFinalizadaEm()).isEqualTo(AGORA);
    }

    @Test
    void deveCalcularAtualizadoEmComoMaiorTimestamp() {
        Execucao execucao = Execucao.reconstitute(UUID.randomUUID(), OS, CLIENTE, VEICULO, "desc",
                StatusExecucao.EM_REPARO, FaseExecucao.REPARO, null, PrioridadeExecucao.padrao(),
                MECANICO, null, null, AGORA, AGORA.plusHours(1), AGORA.plusHours(2),
                AGORA.plusHours(3), null, null, null, null, AGORA, true, null, 0L);

        assertThat(execucao.atualizadoEm()).isEqualTo(AGORA.plusHours(3));
    }

    @Test
    void deveValidarCompatibilidadeDaAdmissao() {
        Execucao execucao = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);

        assertThat(execucao.admissaoCompativel(CLIENTE, VEICULO, " desc ")).isTrue();
        assertThat(execucao.admissaoCompativel(CLIENTE, VEICULO, "outra")).isFalse();
        assertThat(execucao.admissaoCompativel(UUID.randomUUID(), VEICULO, "desc")).isFalse();
    }

    @Test
    void deveIniciarDiagnosticoRegistrandoMecanico() {
        Execucao execucao = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);

        Optional<ExecucaoEvento> evento = execucao.iniciarDiagnostico(MECANICO, "início", AGORA);

        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.EM_DIAGNOSTICO);
        assertThat(execucao.getFase()).isEqualTo(FaseExecucao.DIAGNOSTICO);
        assertThat(execucao.getMecanicoUuid()).isEqualTo(MECANICO);
        assertThat(execucao.getDiagnosticoIniciadoEm()).isEqualTo(AGORA);
        assertThat(evento).isPresent();
        assertThat(evento.get().getTipoEvento()).isEqualTo(TipoEventoExecucao.DIAGNOSTICO_INICIADO);
        assertThat(evento.get().getPayload()).contains(MECANICO.toString());
    }

    @Test
    void deveSerIdempotenteAoIniciarDiagnosticoJaIniciado() {
        Execucao execucao = execucaoEm(StatusExecucao.EM_DIAGNOSTICO, FaseExecucao.DIAGNOSTICO);

        assertThat(execucao.iniciarDiagnostico(null, null, AGORA)).isEmpty();
        assertThat(execucao.iniciarDiagnostico(MECANICO, null, AGORA)).isPresent();
        assertThat(execucao.iniciarDiagnostico(MECANICO, null, AGORA)).isEmpty();
        assertThat(execucao.getMecanicoUuid()).isEqualTo(MECANICO);
    }

    @Test
    void naoDeveIniciarDiagnosticoForaDaFaseDeDiagnostico() {
        Execucao emReparo = execucaoEm(StatusExecucao.EM_REPARO, FaseExecucao.REPARO);

        assertThatThrownBy(() -> emReparo.iniciarDiagnostico(null, null, AGORA))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(409);
    }

    @Test
    void deveFinalizarDiagnosticoComDescricaoEItens() {
        Execucao execucao = execucaoEm(StatusExecucao.EM_DIAGNOSTICO, FaseExecucao.DIAGNOSTICO);
        UUID peca = UUID.fromString("55555555-5555-5555-5555-555555555555");
        UUID servico = UUID.fromString("33333333-3333-3333-3333-333333333333");

        Optional<ExecucaoEvento> evento = execucao.finalizarDiagnostico(
                "Pastilhas gastas", List.of(
                        new ItemDiagnostico(peca, TipoItemDiagnostico.PECA, 4),
                        new ItemDiagnostico(servico, TipoItemDiagnostico.SERVICO, 1)),
                "fim", AGORA);

        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.AGUARDANDO_APROVACAO);
        assertThat(execucao.getDiagnosticoFinalizadoEm()).isEqualTo(AGORA);
        assertThat(evento).isPresent();
        assertThat(evento.get().getTipoEvento()).isEqualTo(TipoEventoExecucao.DIAGNOSTICO_FINALIZADO);
        assertThat(evento.get().getPayload())
                .contains("Pastilhas gastas", peca.toString(), "\"tipo\":\"PECA\"", "\"quantidade\":4");
    }

    @Test
    void deveEscaparCaracteresEspeciaisNoPayloadDoDiagnostico() {
        Execucao execucao = execucaoEm(StatusExecucao.EM_DIAGNOSTICO, FaseExecucao.DIAGNOSTICO);

        Optional<ExecucaoEvento> evento = execucao.finalizarDiagnostico(
                "Linha 1\nLinha\t\"2\"", List.of(), null, AGORA);

        assertThat(evento).isPresent();
        assertThat(evento.get().getPayload())
                .contains("Linha 1\\nLinha\\t\\\"2\\\"")
                .doesNotContain("\n")
                .doesNotContain("\t");
    }

    @Test
    void naoDeveFinalizarDiagnosticoSemDescricao() {
        Execucao execucao = execucaoEm(StatusExecucao.EM_DIAGNOSTICO, FaseExecucao.DIAGNOSTICO);

        assertThatThrownBy(() -> execucao.finalizarDiagnostico(" ", List.of(), null, AGORA))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(400);
    }

    @Test
    void deveSimularAprovacaoSomenteEmAguardandoAprovacao() {
        Execucao aguardando = execucaoEm(StatusExecucao.AGUARDANDO_APROVACAO, FaseExecucao.DIAGNOSTICO);
        Execucao naFila = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);

        assertThat(aguardando.simularAprovacao("simulada", AGORA)).isPresent();
        assertThat(aguardando.getStatus()).isEqualTo(StatusExecucao.AGUARDANDO_REPARO);
        assertThatThrownBy(() -> naFila.simularAprovacao(null, AGORA))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(409);
    }

    @Test
    void deveValidarItemDiagnostico() {
        UUID referencia = UUID.randomUUID();

        assertThatThrownBy(() -> new ItemDiagnostico(null, TipoItemDiagnostico.PECA, 1))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(400);
        assertThatThrownBy(() -> new ItemDiagnostico(referencia, null, 1))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(400);
        assertThatThrownBy(() -> new ItemDiagnostico(referencia, TipoItemDiagnostico.SERVICO, 0))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(400);
    }

    @Test
    void deveIniciarReparoRegistrandoMecanicoObrigatorio() {
        Execucao execucao = execucaoEm(StatusExecucao.AGUARDANDO_REPARO, FaseExecucao.REPARO);

        Optional<ExecucaoEvento> evento = execucao.iniciarReparo(MECANICO, "início", AGORA);

        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.EM_REPARO);
        assertThat(execucao.getFase()).isEqualTo(FaseExecucao.REPARO);
        assertThat(execucao.getMecanicoUuid()).isEqualTo(MECANICO);
        assertThat(execucao.getReparoIniciadoEm()).isEqualTo(AGORA);
        assertThat(evento).isPresent();
        assertThat(evento.get().getTipoEvento()).isEqualTo(TipoEventoExecucao.REPARO_INICIADO);

        assertThatThrownBy(() -> execucaoEm(StatusExecucao.AGUARDANDO_REPARO,
                FaseExecucao.REPARO).iniciarReparo(null, null, AGORA))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(400);
    }

    @Test
    void deveSerIdempotenteAoIniciarReparoJaIniciado() {
        Execucao execucao = execucaoEm(StatusExecucao.EM_REPARO, FaseExecucao.REPARO);

        assertThat(execucao.iniciarReparo(MECANICO, null, AGORA)).isPresent();
        assertThat(execucao.iniciarReparo(MECANICO, null, AGORA)).isEmpty();
        assertThat(execucao.getMecanicoUuid()).isEqualTo(MECANICO);
    }

    @Test
    void naoDeveIniciarReparoForaDaFaseDeReparo() {
        Execucao naFila = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);

        assertThatThrownBy(() -> naFila.iniciarReparo(MECANICO, null, AGORA))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(409);
    }

    @Test
    void devePausarERetomarParaOStatusAnterior() {
        Execucao execucao = execucaoEm(StatusExecucao.EM_REPARO, FaseExecucao.REPARO);

        Optional<ExecucaoEvento> pausa = execucao.pausar("Aguardando peça", AGORA);

        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.PAUSADA);
        assertThat(execucao.getStatusAnteriorPausa()).isEqualTo(StatusExecucao.EM_REPARO);
        assertThat(execucao.getMotivoPausa()).isEqualTo("Aguardando peça");
        assertThat(pausa).isPresent();
        assertThat(pausa.get().getTipoEvento()).isEqualTo(TipoEventoExecucao.EXECUCAO_PAUSADA);

        Optional<ExecucaoEvento> retomada = execucao.retomar("Peça recebida", AGORA);

        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.EM_REPARO);
        assertThat(execucao.getStatusAnteriorPausa()).isNull();
        assertThat(retomada).isPresent();
        assertThat(retomada.get().getTipoEvento()).isEqualTo(TipoEventoExecucao.EXECUCAO_RETOMADA);
    }

    @Test
    void naoDevePausarSemMotivoNemForaDaExecucao() {
        Execucao emReparo = execucaoEm(StatusExecucao.EM_REPARO, FaseExecucao.REPARO);
        Execucao naFila = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);

        assertThatThrownBy(() -> emReparo.pausar(" ", AGORA))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(400);
        assertThatThrownBy(() -> naFila.pausar("motivo", AGORA))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(409);
    }

    @Test
    void naoDeveRetomarSemPausa() {
        Execucao emReparo = execucaoEm(StatusExecucao.EM_REPARO, FaseExecucao.REPARO);

        assertThatThrownBy(() -> emReparo.retomar(null, AGORA))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(409);
    }

    @Test
    void deveSolicitarFinalizacaoEMarcarFalhaEReprocessar() {
        Execucao execucao = execucaoEm(StatusExecucao.EM_REPARO, FaseExecucao.REPARO);

        Optional<ExecucaoEvento> solicitacao = execucao.solicitarFinalizacao("fim", AGORA);

        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.FINALIZACAO_SOLICITADA);
        assertThat(execucao.getFinalizacaoSolicitadaEm()).isEqualTo(AGORA);
        assertThat(solicitacao).isPresent();
        assertThat(solicitacao.get().getTipoEvento())
                .isEqualTo(TipoEventoExecucao.FINALIZACAO_SOLICITADA);

        Optional<ExecucaoEvento> falha = execucao.marcarFalhaFinalizacao(null, AGORA);

        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.FALHA_FINALIZACAO);
        assertThat(falha).isPresent();
        assertThat(falha.get().getTipoEvento()).isEqualTo(TipoEventoExecucao.FINALIZACAO_FALHOU);

        Optional<ExecucaoEvento> reprocessamento = execucao.reprocessarFinalizacao("retry", AGORA);

        assertThat(execucao.getStatus()).isEqualTo(StatusExecucao.FINALIZACAO_SOLICITADA);
        assertThat(reprocessamento).isPresent();
        assertThat(reprocessamento.get().getTipoEvento())
                .isEqualTo(TipoEventoExecucao.FINALIZACAO_SOLICITADA);
    }

    @Test
    void naoDeveFinalizarForaDeEmReparoNemReprocessarForaDeFalha() {
        Execucao naFila = Execucao.criar(OS, CLIENTE, VEICULO, "desc", null, AGORA);
        Execucao emReparo = execucaoEm(StatusExecucao.EM_REPARO, FaseExecucao.REPARO);

        assertThatThrownBy(() -> naFila.solicitarFinalizacao(null, AGORA))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(409);
        assertThatThrownBy(() -> emReparo.reprocessarFinalizacao(null, AGORA))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(409);
    }

    private Execucao execucaoEm(StatusExecucao status, FaseExecucao fase) {
        return Execucao.reconstitute(UUID.randomUUID(), OS, CLIENTE, VEICULO, "desc",
                status, fase, null, PrioridadeExecucao.padrao(), null, null, null,
                AGORA, null, null, null, null, null, null, null, AGORA,
                status.filaStatus() != null, null, 0L);
    }
}
