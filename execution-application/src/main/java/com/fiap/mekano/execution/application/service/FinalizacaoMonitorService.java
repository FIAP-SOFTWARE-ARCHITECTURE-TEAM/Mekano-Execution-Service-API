package com.fiap.mekano.execution.application.service;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.exception.Messages;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.ExecucaoEvento;
import com.fiap.mekano.execution.domain.model.OrigemEvento;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.port.in.FinalizacaoMonitorUseCase;
import com.fiap.mekano.execution.domain.port.out.ExecucaoEventoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.ExecucaoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.OsClientPort;
import com.fiap.mekano.execution.domain.port.out.RelogioPort;
import com.fiap.mekano.execution.domain.valueobject.StatusOs;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Monitor da finalização assíncrona.
 *
 * <p>O {@code FinalizacaoTimeoutJob} chama {@link #verificarPendentes()} após o timeout para
 * confirmar no OS as finalizações já concluídas e marcar {@code FALHA_FINALIZACAO} quando não
 * houve confirmação. O {@code ReconciliacaoJob} opcional chama {@link #reconciliar()} para
 * confirmar execuções que já foram finalizadas no OS.</p>
 */
@ApplicationScoped
public class FinalizacaoMonitorService implements FinalizacaoMonitorUseCase {

    private static final Logger LOG = Logger.getLogger(FinalizacaoMonitorService.class);
    private static final int LOTE = 50;

    private final ExecucaoRepositoryPort execucaoRepository;
    private final ExecucaoEventoRepositoryPort eventoRepository;
    private final OsClientPort osClientPort;
    private final RelogioPort relogio;
    private final long timeoutMinutos;

    /**
     * Cria o monitor.
     *
     * @param execucaoRepository repositório de execuções
     * @param eventoRepository   repositório de histórico
     * @param osClientPort       porta de consulta ao OS
     * @param relogio            relógio de domínio
     * @param timeoutMinutos     minutos até considerar a finalização como não confirmada
     */
    @Inject
    public FinalizacaoMonitorService(ExecucaoRepositoryPort execucaoRepository,
                                     ExecucaoEventoRepositoryPort eventoRepository,
                                     OsClientPort osClientPort,
                                     RelogioPort relogio,
                                     @ConfigProperty(name = "mekano.execution.finalizacao-timeout-minutos",
                                             defaultValue = "10") long timeoutMinutos) {
        this.execucaoRepository = execucaoRepository;
        this.eventoRepository = eventoRepository;
        this.osClientPort = osClientPort;
        this.relogio = relogio;
        this.timeoutMinutos = Math.max(0, timeoutMinutos);
    }

    @Override
    @Transactional
    public int verificarPendentes() {
        List<Execucao> pendentes = execucaoRepository.listarPorStatuses(
                List.of(StatusExecucao.FINALIZACAO_SOLICITADA), LOTE);
        if (pendentes.isEmpty()) {
            return 0;
        }
        LocalDateTime limite = relogio.agora().minusMinutes(timeoutMinutos);
        int alteradas = 0;
        for (Execucao execucao : pendentes) {
            LocalDateTime solicitadaEm = execucao.getFinalizacaoSolicitadaEm();
            if (solicitadaEm != null && solicitadaEm.isAfter(limite)) {
                continue;
            }
            ResultadoConsulta consulta = confirmarSeFinalizada(execucao);
            if (consulta == ResultadoConsulta.CONFIRMADA) {
                alteradas++;
                continue;
            }
            if (consulta == ResultadoConsulta.NAO_CONFIRMADA && marcarFalha(execucao)) {
                alteradas++;
            }
        }
        return alteradas;
    }

    @Override
    @Transactional
    public int reconciliar() {
        List<Execucao> candidatas = execucaoRepository.listarPorStatuses(
                List.of(StatusExecucao.FINALIZACAO_SOLICITADA, StatusExecucao.FALHA_FINALIZACAO), LOTE);
        int alteradas = 0;
        for (Execucao execucao : candidatas) {
            if (confirmarSeFinalizada(execucao) == ResultadoConsulta.CONFIRMADA) {
                alteradas++;
            }
        }
        return alteradas;
    }

    private ResultadoConsulta confirmarSeFinalizada(Execucao execucao) {
        StatusOs status;
        try {
            status = osClientPort.consultarStatus(execucao.getOsUuid());
        } catch (AppException ex) {
            if (ex.getStatus() == 404) {
                LOG.warnf("OS %s não encontrada no OS Service durante a reconciliação",
                        execucao.getOsUuid());
            } else {
                LOG.warnf(ex, "Falha ao consultar o OS %s; estado preservado",
                        execucao.getOsUuid());
            }
            return ResultadoConsulta.INDISPONIVEL;
        }
        if (!status.estaEm("FINALIZADA")) {
            return ResultadoConsulta.NAO_CONFIRMADA;
        }
        Optional<ExecucaoEvento> evento = execucao.finalizar(OrigemEvento.RECONCILIACAO,
                "Finalização confirmada pelo OS", relogio.agora());
        if (evento.isEmpty()) {
            return ResultadoConsulta.NAO_CONFIRMADA;
        }
        execucaoRepository.salvar(execucao);
        eventoRepository.salvar(evento.get());
        return ResultadoConsulta.CONFIRMADA;
    }

    private boolean marcarFalha(Execucao execucao) {
        Optional<ExecucaoEvento> evento = execucao.marcarFalhaFinalizacao(
                Messages.finalizacaoNaoConfirmada(), relogio.agora());
        if (evento.isEmpty()) {
            return false;
        }
        execucaoRepository.salvar(execucao);
        eventoRepository.salvar(evento.get());
        LOG.warnf("Finalização da OS %s marcada como FALHA_FINALIZACAO após timeout",
                execucao.getOsUuid());
        return true;
    }

    /**
     * Resultado da consulta ao OS durante o monitoramento.
     */
    private enum ResultadoConsulta {

        /** OS confirmou {@code FINALIZADA}. */
        CONFIRMADA,

        /** OS respondeu, mas ainda não está finalizada. */
        NAO_CONFIRMADA,

        /** OS indisponível; o estado local é preservado para nova tentativa. */
        INDISPONIVEL
    }
}
