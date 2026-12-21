package com.fiap.mekano.execution.domain.model;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Regras de pertencimento e ordenação da fila (RN-013) e saída/recriação (RN-043). */
class FilaExecucaoDominioTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 12, 10, 0);
    private static final UUID OS = UUID.randomUUID();

    @Test
    void deveMapearStatusParaParticoesDaFila() {
        assertThat(StatusExecucao.AGUARDANDO_DIAGNOSTICO.filaStatus()).isEqualTo(FilaStatus.RECEBIDA);
        assertThat(StatusExecucao.EM_DIAGNOSTICO.filaStatus()).isEqualTo(FilaStatus.EM_DIAGNOSTICO);
        assertThat(StatusExecucao.AGUARDANDO_APROVACAO.filaStatus()).isEqualTo(FilaStatus.AGUARDANDO_APROVACAO);
        assertThat(StatusExecucao.AGUARDANDO_REPARO.filaStatus()).isEqualTo(FilaStatus.AGUARDANDO_EXECUCAO);
        assertThat(StatusExecucao.EM_REPARO.filaStatus()).isEqualTo(FilaStatus.EM_EXECUCAO);
        assertThat(StatusExecucao.PAUSADA.filaStatus()).isEqualTo(FilaStatus.EM_EXECUCAO);
    }

    @Test
    void naoDeveColocarNaFilaStatusTerminaisOuDeFinalizacao() {
        assertThat(StatusExecucao.FINALIZACAO_SOLICITADA.filaStatus()).isNull();
        assertThat(StatusExecucao.FALHA_FINALIZACAO.filaStatus()).isNull();
        assertThat(StatusExecucao.FINALIZADA.filaStatus()).isNull();
        assertThat(StatusExecucao.CANCELADA.filaStatus()).isNull();
    }

    @Test
    void deveOrdenarPartesDaFilaDoMaisAdiantadoAoMaisInicial() {
        assertThat(FilaStatus.values()).containsExactly(FilaStatus.EM_EXECUCAO,
                FilaStatus.AGUARDANDO_EXECUCAO, FilaStatus.AGUARDANDO_APROVACAO,
                FilaStatus.EM_DIAGNOSTICO, FilaStatus.RECEBIDA);
        assertThat(FilaStatus.ordemDaFila()).containsExactly(FilaStatus.values());
    }

    @Test
    void deveGerarChaveDeOrdemComPrioridadeNoveNaFrente() {
        Execucao alta = Execucao.criar(OS, UUID.randomUUID(), UUID.randomUUID(), "d", PrioridadeExecucao.de(9), AGORA);
        Execucao baixa = Execucao.criar(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "d",
                PrioridadeExecucao.de(0), AGORA);

        assertThat(alta.filaOrdem()).isPresent();
        assertThat(alta.filaOrdem().get()).startsWith("0#");
        assertThat(baixa.filaOrdem().get()).startsWith("9#");
        assertThat(alta.filaOrdem().get()).isLessThan(baixa.filaOrdem().get());
    }

    @Test
    void deveManterDesempateDosMaisAntigosPrimeiro() {
        UUID outra = UUID.randomUUID();
        Execucao antiga = Execucao.criar(OS, UUID.randomUUID(), UUID.randomUUID(), "d", null, AGORA);
        Execucao nova = Execucao.criar(outra, UUID.randomUUID(), UUID.randomUUID(), "d", null, AGORA.plusMinutes(1));

        assertThat(antiga.filaOrdem().get()).isLessThan(nova.filaOrdem().get());
    }

    @Test
    void deveSairDaFilaEmAprovacaoEVoltarComNovaDataDeEntrada() {
        Execucao execucao = emStatus(StatusExecucao.AGUARDANDO_REPARO, FaseExecucao.REPARO);

        // RN-043: retorno ao orçamento tira a OS da fila.
        execucao.retirarDaFilaPorRecusaDeReserva(OrigemEvento.RECONCILIACAO, null, AGORA.plusHours(1));
        assertThat(execucao.estaNaFila()).isFalse();
        assertThat(execucao.filaStatus()).isEmpty();
        assertThat(execucao.filaOrdem()).isEmpty();

        // Reaprovação recria na fila com ENTROU_EM novo e prioridade preservada.
        LocalDateTime reaprovacao = AGORA.plusHours(5);
        execucao.aplicarStatus(StatusExecucao.AGUARDANDO_REPARO, OrigemEvento.EVENTO_OS, null, reaprovacao);

        assertThat(execucao.estaNaFila()).isTrue();
        assertThat(execucao.getEntrouEm()).isEqualTo(reaprovacao);
        assertThat(execucao.getPrioridade().getValor()).isEqualTo(7);
        assertThat(execucao.filaStatus()).contains(FilaStatus.AGUARDANDO_EXECUCAO);
    }

    @Test
    void naoDeveAlterarMecanicoNemPrioridadeDeOsForaDaFila() {
        Execucao execucao = Execucao.criar(OS, UUID.randomUUID(), UUID.randomUUID(), "d", null, AGORA);
        execucao.cancelar("cancelada", OrigemEvento.EVENTO_OS, AGORA);

        assertThat(execucao.estaNaFila()).isFalse();
        assertThatThrownBy(() -> execucao.alterarPrioridade(PrioridadeExecucao.de(1), null, AGORA))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(404);
        assertThatThrownBy(() -> execucao.atribuirMecanico(UUID.randomUUID(), null, AGORA))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(404);
    }

    @Test
    void deveManterEstadoAoPausarDuasVezes() {
        Execucao execucao = emStatus(StatusExecucao.EM_REPARO, FaseExecucao.REPARO);
        execucao.pausar("peça", AGORA);

        assertThatThrownBy(() -> execucao.pausar("outra", AGORA))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(409);
    }

    private Execucao emStatus(StatusExecucao status, FaseExecucao fase) {
        return Execucao.reconstitute(UUID.randomUUID(), OS, UUID.randomUUID(), UUID.randomUUID(), "d",
                status, fase, null, PrioridadeExecucao.de(7), null, null, null,
                AGORA, null, null, null, null, null, null, null, AGORA, true, null, 0L);
    }
}
