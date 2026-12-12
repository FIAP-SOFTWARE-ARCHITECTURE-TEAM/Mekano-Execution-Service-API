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

/**
 * Consultas da fila de execução.
 */
@ApplicationScoped
public class FilaExecucaoService implements FilaUseCase {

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

        List<ItemFila> content = execucaoRepository.listarFila(aplicado).stream()
                .map(this::toItemFila)
                .toList();
        long total = execucaoRepository.contarFila(aplicado);
        return new Pagina<>(content, aplicado.page(), aplicado.size(), total);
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
        return toItemFila(execucao);
    }

    private ItemFila toItemFila(Execucao execucao) {
        long itensAFrente = execucaoRepository.contarAntesNaFila(execucao.getFase(),
                execucao.getPrioridade().getValor(), execucao.getEntrouEm(), execucao.getId());
        return new ItemFila(execucao, itensAFrente + 1, tempoEsperaMinutos(execucao));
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
