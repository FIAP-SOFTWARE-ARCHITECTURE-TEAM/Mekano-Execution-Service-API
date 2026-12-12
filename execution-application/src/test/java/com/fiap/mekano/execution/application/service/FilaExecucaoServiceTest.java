package com.fiap.mekano.execution.application.service;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.Pagina;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.port.in.query.FiltroFila;
import com.fiap.mekano.execution.domain.port.in.query.ItemFila;
import com.fiap.mekano.execution.domain.port.out.ExecucaoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.RelogioPort;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FilaExecucaoServiceTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 12, 10, 0);
    private static final UUID OS_1 = UUID.fromString("77777777-7777-7777-7777-777777777771");
    private static final UUID OS_2 = UUID.fromString("77777777-7777-7777-7777-777777777772");
    private static final UUID CLIENTE = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID VEICULO = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @Mock
    private ExecucaoRepositoryPort execucaoRepository;
    @Mock
    private RelogioPort relogio;

    private FilaExecucaoService service;

    @BeforeEach
    void setUp() {
        service = new FilaExecucaoService(execucaoRepository, relogio);
    }

    @Test
    void deveListarFilaComPosicaoETempoDeEspera() {
        Execucao primeira = execucao(OS_1, 1L, AGORA.minusMinutes(30), 1);
        Execucao segunda = execucao(OS_2, 2L, AGORA.minusMinutes(10), 3);
        when(execucaoRepository.listarFila(any())).thenReturn(List.of(primeira, segunda));
        when(execucaoRepository.contarFila(any())).thenReturn(2L);
        when(execucaoRepository.contarAntesNaFila(any(), anyInt(), any(), any())).thenReturn(0L, 1L);
        when(relogio.agora()).thenReturn(AGORA);

        Pagina<ItemFila> pagina = service.listar(new FiltroFila(FaseExecucao.DIAGNOSTICO, null, null, null, 0, 20));

        assertThat(pagina.content()).hasSize(2);
        assertThat(pagina.totalElements()).isEqualTo(2);
        assertThat(pagina.totalPages()).isEqualTo(1);
        assertThat(pagina.content().get(0).posicao()).isEqualTo(1);
        assertThat(pagina.content().get(0).tempoEsperaMinutos()).isEqualTo(30);
        assertThat(pagina.content().get(1).posicao()).isEqualTo(2);
        assertThat(pagina.content().get(1).tempoEsperaMinutos()).isEqualTo(10);
    }

    @Test
    void deveConsultarItemDaFila() {
        Execucao execucao = execucao(OS_1, 1L, AGORA.minusMinutes(5), 5);
        when(execucaoRepository.buscarPorOsUuid(OS_1)).thenReturn(Optional.of(execucao));
        when(execucaoRepository.contarAntesNaFila(any(), anyInt(), any(), any())).thenReturn(2L);
        when(relogio.agora()).thenReturn(AGORA);

        ItemFila item = service.consultar(OS_1);

        assertThat(item.posicao()).isEqualTo(3);
        assertThat(item.execucao().getOsUuid()).isEqualTo(OS_1);
    }

    @Test
    void deveRetornar404QuandoNaoEstiverNaFila() {
        Execucao execucao = Execucao.reconstitute(1L, UUID.randomUUID(), OS_1, CLIENTE, VEICULO, "desc",
                StatusExecucao.EM_REPARO, FaseExecucao.REPARO, null, PrioridadeExecucao.padrao(),
                null, null, null, AGORA, AGORA, AGORA, AGORA, null, null, null, null, 0L);
        when(execucaoRepository.buscarPorOsUuid(OS_1)).thenReturn(Optional.of(execucao));

        assertThatThrownBy(() -> service.consultar(OS_1))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(404);
    }

    @Test
    void deveRetornar404QuandoExecucaoNaoExiste() {
        when(execucaoRepository.buscarPorOsUuid(OS_1)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.consultar(OS_1))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(404);
    }

    private Execucao execucao(UUID osUuid, Long id, LocalDateTime entrouEm, int prioridade) {
        return Execucao.reconstitute(id, UUID.randomUUID(), osUuid, CLIENTE, VEICULO, "desc",
                StatusExecucao.AGUARDANDO_DIAGNOSTICO, FaseExecucao.DIAGNOSTICO, null,
                PrioridadeExecucao.de(prioridade), null, null, null, entrouEm,
                null, null, null, null, null, null, null, 0L);
    }
}
