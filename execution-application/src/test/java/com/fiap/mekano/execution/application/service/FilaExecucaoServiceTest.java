package com.fiap.mekano.execution.application.service;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.OrigemEvento;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.model.Pagina;
import com.fiap.mekano.execution.domain.port.in.query.FiltroFila;
import com.fiap.mekano.execution.domain.port.in.query.ItemFila;
import com.fiap.mekano.execution.domain.port.out.MudancaExecucao;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** RN-013: ordem da fila, prioridade manual 0-9 (9 maior), desempate por entrada e exclusões. */
class FilaExecucaoServiceTest {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 12, 8, 0);
    private static final FiltroFila TUDO = new FiltroFila(null, null, null, null, 0, 50);

    private MemoriaExecucao memoria;
    private FilaExecucaoService fila;

    @BeforeEach
    void setUp() {
        memoria = new MemoriaExecucao();
        fila = new FilaExecucaoService(memoria, () -> T0.plusHours(10));
    }

    private Execucao nova(StatusExecucao status, int prioridade, LocalDateTime entrouEm) {
        UUID os = UUID.randomUUID();
        FaseExecucao fase = status.fasePadrao();
        Execucao e = Execucao.reconstitute(UUID.randomUUID(), os, UUID.randomUUID(), UUID.randomUUID(), "d",
                status, fase, null, PrioridadeExecucao.de(prioridade), null, null, null,
                entrouEm, null, null, null, null, null, null, null, entrouEm,
                status.filaStatus() != null, null, null);
        memoria.gravar(MudancaExecucao.comando(e, List.of(), List.of(), entrouEm));
        return e;
    }

    private List<UUID> ordem() {
        return fila.listar(TUDO).content().stream().map(i -> i.execucao().getOsUuid()).toList();
    }

    @Test
    void deveOrdenarPorStatusDoMaisAdiantadoAoMaisInicial() {
        Execucao recebida = nova(StatusExecucao.AGUARDANDO_DIAGNOSTICO, 9, T0);
        Execucao diagnostico = nova(StatusExecucao.EM_DIAGNOSTICO, 9, T0);
        Execucao aprovacao = nova(StatusExecucao.AGUARDANDO_APROVACAO, 9, T0);
        Execucao aguardando = nova(StatusExecucao.AGUARDANDO_REPARO, 0, T0);
        Execucao emReparo = nova(StatusExecucao.EM_REPARO, 0, T0);

        assertThat(ordem()).containsExactly(emReparo.getOsUuid(), aguardando.getOsUuid(),
                aprovacao.getOsUuid(), diagnostico.getOsUuid(), recebida.getOsUuid());
    }

    @Test
    void deveOrdenarPorPrioridadeComNoveNaFrenteEDepoisPorMaisAntiga() {
        Execucao p5Antiga = nova(StatusExecucao.AGUARDANDO_REPARO, 5, T0);
        Execucao p9 = nova(StatusExecucao.AGUARDANDO_REPARO, 9, T0.plusHours(2));
        Execucao p5Nova = nova(StatusExecucao.AGUARDANDO_REPARO, 5, T0.plusHours(1));
        Execucao p0 = nova(StatusExecucao.AGUARDANDO_REPARO, 0, T0.minusHours(5));

        assertThat(ordem()).containsExactly(p9.getOsUuid(), p5Antiga.getOsUuid(), p5Nova.getOsUuid(),
                p0.getOsUuid());
    }

    @Test
    void naoDeveListarFinalizadasEntreguesCanceladasNemFinalizacaoSolicitadaOuFalha() {
        Execucao visivel = nova(StatusExecucao.EM_REPARO, 5, T0);
        nova(StatusExecucao.FINALIZADA, 5, T0);
        nova(StatusExecucao.CANCELADA, 5, T0);
        nova(StatusExecucao.FINALIZACAO_SOLICITADA, 5, T0);
        nova(StatusExecucao.FALHA_FINALIZACAO, 5, T0);

        assertThat(ordem()).containsExactly(visivel.getOsUuid());
    }

    @Test
    void deveRecriarNaFilaComNovaDataDeEntradaPreservandoPrioridade() {
        Execucao primeira = nova(StatusExecucao.AGUARDANDO_REPARO, 5, T0);
        Execucao segunda = nova(StatusExecucao.AGUARDANDO_REPARO, 5, T0.plusHours(1));
        assertThat(ordem()).containsExactly(primeira.getOsUuid(), segunda.getOsUuid());

        // RN-043: a primeira volta à aprovação (sai) e é reaprovada (recriada com data nova).
        primeira.retirarDaFilaPorRecusaDeReserva(OrigemEvento.RECONCILIACAO, null, T0.plusHours(2));
        memoria.gravar(MudancaExecucao.comando(primeira, List.of(), List.of(), T0));
        assertThat(ordem()).containsExactly(segunda.getOsUuid());

        primeira.aplicarStatus(StatusExecucao.AGUARDANDO_REPARO, OrigemEvento.RECONCILIACAO, null, T0.plusHours(3));
        memoria.gravar(MudancaExecucao.comando(primeira, List.of(), List.of(), T0));

        assertThat(ordem()).containsExactly(segunda.getOsUuid(), primeira.getOsUuid());
        assertThat(primeira.getEntrouEm()).isEqualTo(T0.plusHours(3));
        assertThat(primeira.getPrioridade().getValor()).isEqualTo(5);
    }

    @Test
    void deveFiltrarPorPrioridadeEInformarPosicaoGlobalETempoDeEspera() {
        Execucao alta = nova(StatusExecucao.AGUARDANDO_REPARO, 9, T0);
        Execucao media = nova(StatusExecucao.AGUARDANDO_REPARO, 5, T0);

        Pagina<ItemFila> pagina = fila.listar(new FiltroFila(null, null, null, 5, 0, 10));

        assertThat(pagina.content()).hasSize(1);
        ItemFila item = pagina.content().get(0);
        assertThat(item.execucao().getOsUuid()).isEqualTo(media.getOsUuid());
        assertThat(item.posicao()).isEqualTo(2);
        assertThat(item.tempoEsperaMinutos()).isEqualTo(600);
        assertThat(alta.getOsUuid()).isNotNull();
    }

    @Test
    void devePaginarAFila() {
        for (int i = 0; i < 5; i++) {
            nova(StatusExecucao.AGUARDANDO_REPARO, 5, T0.plusMinutes(i));
        }

        Pagina<ItemFila> segunda = fila.listar(new FiltroFila(null, null, null, null, 1, 2));

        assertThat(segunda.content()).hasSize(2);
        assertThat(segunda.content().get(0).posicao()).isEqualTo(3);
        assertThat(segunda.totalElements()).isEqualTo(5);
    }

    @Test
    void deveConsultarItemEResponder404ParaOsForaDaFila() {
        Execucao dentro = nova(StatusExecucao.EM_REPARO, 5, T0);
        Execucao fora = nova(StatusExecucao.FINALIZADA, 5, T0);

        assertThat(fila.consultar(dentro.getOsUuid()).posicao()).isEqualTo(1);
        assertThatThrownBy(() -> fila.consultar(fora.getOsUuid()))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(404);
        assertThatThrownBy(() -> fila.consultar(UUID.randomUUID()))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(404);
        assertThatThrownBy(() -> fila.consultar(null))
                .isInstanceOf(AppException.class).extracting("status").isEqualTo(400);
    }
}
