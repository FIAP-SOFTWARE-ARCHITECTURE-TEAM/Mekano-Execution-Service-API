package com.fiap.mekano.execution.application.service;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.exception.Messages;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.Pagina;
import com.fiap.mekano.execution.domain.port.in.FilaUseCase;
import com.fiap.mekano.execution.domain.port.in.query.FiltroFila;
import com.fiap.mekano.execution.domain.port.in.query.ItemFila;
import com.fiap.mekano.execution.domain.port.out.ExecucaoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.RelogioPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * Consultas da fila de execução (RN-013).
 *
 * <p>A fila vem do repositório já na ordem da RN: status (Em execução, Aguardando execução,
 * Aguardando aprovação, Em diagnóstico, Recebida), prioridade manual (9 é a mais alta) e a mais
 * antiga primeiro. A posição é o lugar do item na fila completa; a paginação é feita aqui.</p>
 */
@ApplicationScoped
public class FilaExecucaoService implements FilaUseCase {

    private static final FiltroFila SEM_FILTRO = new FiltroFila(null, null, null, null, 0, Integer.MAX_VALUE);

    private final ExecucaoRepositoryPort execucaoRepository;
    private final RelogioPort relogio;

    /**
     * Cria o serviço.
     *
     * @param execucaoRepository repositório de execuções
     * @param relogio            relógio de domínio
     */
    @Inject
    public FilaExecucaoService(ExecucaoRepositoryPort execucaoRepository, RelogioPort relogio) {
        this.execucaoRepository = execucaoRepository;
        this.relogio = relogio;
    }

    @Override
    public Pagina<ItemFila> listar(FiltroFila filtro) {
        FiltroFila aplicado = filtro == null
                ? new FiltroFila(null, null, null, null, 0, 20)
                : filtro;

        List<Execucao> fila = execucaoRepository.listarFila(aplicado);
        List<Execucao> filaCompleta = temFiltro(aplicado) ? execucaoRepository.listarFila(SEM_FILTRO) : fila;

        int inicio = (int) Math.min((long) aplicado.page() * aplicado.size(), fila.size());
        int fim = (int) Math.min((long) inicio + aplicado.size(), fila.size());
        List<ItemFila> content = fila.subList(inicio, fim).stream()
                .map(execucao -> toItemFila(execucao, posicao(filaCompleta, execucao)))
                .toList();
        return new Pagina<>(content, aplicado.page(), aplicado.size(), fila.size());
    }

    @Override
    public ItemFila consultar(UUID osUuid) {
        if (osUuid == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("osUuid"));
        }
        Execucao execucao = execucaoRepository.buscarPorOsUuid(osUuid)
                .orElseThrow(() -> AppException.naoEncontrado(Messages.execucaoNaoEncontrada(osUuid)));
        if (!execucao.estaNaFila()) {
            throw AppException.naoEncontrado(Messages.itemFilaNaoEncontrado(osUuid));
        }
        List<Execucao> filaCompleta = execucaoRepository.listarFila(SEM_FILTRO);
        return toItemFila(execucao, posicao(filaCompleta, execucao));
    }

    private boolean temFiltro(FiltroFila filtro) {
        return filtro.fase() != null || filtro.status() != null
                || filtro.mecanicoUuid() != null || filtro.prioridade() != null;
    }

    private long posicao(List<Execucao> fila, Execucao execucao) {
        return IntStream.range(0, fila.size())
                .filter(i -> fila.get(i).getOsUuid().equals(execucao.getOsUuid()))
                .findFirst()
                .orElse(fila.size()) + 1L;
    }

    private ItemFila toItemFila(Execucao execucao, long posicao) {
        return new ItemFila(execucao, posicao, tempoEsperaMinutos(execucao));
    }

    private long tempoEsperaMinutos(Execucao execucao) {
        LocalDateTime inicio = execucao.getEntrouEm();
        if (inicio == null) {
            return 0;
        }
        long minutos = Duration.between(inicio, relogio.agora()).toMinutes();
        return Math.max(minutos, 0);
    }
}
