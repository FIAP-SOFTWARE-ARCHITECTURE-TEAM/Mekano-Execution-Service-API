package com.fiap.mekano.execution.application.service;

import com.fiap.mekano.execution.domain.event.EventoDesconhecido;
import com.fiap.mekano.execution.domain.event.EventoOs;
import com.fiap.mekano.execution.domain.event.OrdemDeServicoCriadaEvento;
import com.fiap.mekano.execution.domain.event.OsCanceladaEvento;
import com.fiap.mekano.execution.domain.event.OsExecucaoIniciadaEvento;
import com.fiap.mekano.execution.domain.event.OsFinalizadaEvento;
import com.fiap.mekano.execution.domain.event.OsTransitionedEvento;
import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.exception.Messages;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.ExecucaoEvento;
import com.fiap.mekano.execution.domain.model.OrigemEvento;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.port.in.ExecucaoUseCase;
import com.fiap.mekano.execution.domain.port.in.ProcessarEventoOsUseCase;
import com.fiap.mekano.execution.domain.port.in.ResultadoProcessamento;
import com.fiap.mekano.execution.domain.port.in.command.AdmitirExecucaoCommand;
import com.fiap.mekano.execution.domain.port.out.ExecucaoEventoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.ExecucaoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.ProcessedEventPort;
import com.fiap.mekano.execution.domain.port.out.RelogioPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Processa os eventos inbound do OS com idempotência por {@code eventId}.
 *
 * <p>O evento é verificado antes do processamento e marcado como processado na mesma
 * transação; em erro a transação reverte e a mensagem é reentregue pelo SQS.</p>
 */
@ApplicationScoped
public class OsEventService implements ProcessarEventoOsUseCase {

    private static final Logger LOG = Logger.getLogger(OsEventService.class);

    private final ExecucaoUseCase execucaoUseCase;
    private final ExecucaoRepositoryPort execucaoRepository;
    private final ExecucaoEventoRepositoryPort eventoRepository;
    private final ProcessedEventPort processedEventPort;
    private final RelogioPort relogio;

    /**
     * Cria o serviço.
     *
     * @param execucaoUseCase    casos de uso de execução
     * @param execucaoRepository repositório de execuções
     * @param eventoRepository   repositório de histórico
     * @param processedEventPort porta de idempotência
     * @param relogio            relógio de domínio
     */
    @Inject
    public OsEventService(ExecucaoUseCase execucaoUseCase,
                          ExecucaoRepositoryPort execucaoRepository,
                          ExecucaoEventoRepositoryPort eventoRepository,
                          ProcessedEventPort processedEventPort,
                          RelogioPort relogio) {
        this.execucaoUseCase = execucaoUseCase;
        this.execucaoRepository = execucaoRepository;
        this.eventoRepository = eventoRepository;
        this.processedEventPort = processedEventPort;
        this.relogio = relogio;
    }

    /**
     * Processa um evento inbound de forma idempotente.
     *
     * @param evento evento recebido
     * @return resultado do processamento
     */
    @Override
    @Transactional
    public ResultadoProcessamento processar(EventoOs evento) {
        if (evento == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("evento"));
        }
        UUID eventId = Objects.requireNonNull(evento.eventId(),
                Messages.campoObrigatorio("eventId"));

        if (processedEventPort.jaProcessado(eventId)) {
            LOG.infof("Evento %s (%s) já processado; ignorando duplicidade", eventId, evento.tipo());
            return ResultadoProcessamento.DUPLICADO;
        }

        ResultadoProcessamento resultado = despachar(evento);
        processedEventPort.registrar(eventId, evento.tipo());
        return resultado;
    }

    private ResultadoProcessamento despachar(EventoOs evento) {
        if (evento instanceof OrdemDeServicoCriadaEvento criada) {
            return admitir(criada);
        }
        if (evento instanceof OsTransitionedEvento transicao) {
            return reconciliar(transicao);
        }
        if (evento instanceof OsExecucaoIniciadaEvento iniciada) {
            return confirmarExecucao(iniciada);
        }
        if (evento instanceof OsFinalizadaEvento finalizada) {
            return confirmarFinalizacao(finalizada);
        }
        if (evento instanceof OsCanceladaEvento cancelada) {
            return cancelar(cancelada);
        }
        if (evento instanceof EventoDesconhecido) {
            LOG.infof("Evento %s sem handler no Execution; marcado como processado", evento.tipo());
            return ResultadoProcessamento.IGNORADO;
        }
        LOG.warnf("Tipo de evento não mapeado: %s", evento.tipo());
        return ResultadoProcessamento.IGNORADO;
    }

    private ResultadoProcessamento admitir(OrdemDeServicoCriadaEvento evento) {
        try {
            execucaoUseCase.admitir(new AdmitirExecucaoCommand(evento.osUuid(), evento.clienteUuid(),
                    evento.veiculoUuid(), evento.descricaoProblema(), null, null));
            return ResultadoProcessamento.PROCESSADO;
        } catch (AppException ex) {
            if (ex.getStatus() == 409) {
                LOG.warnf("OS %s já admitida com dados divergentes; evento %s marcado como processado",
                        evento.osUuid(), evento.eventId());
                return ResultadoProcessamento.IGNORADO;
            }
            throw ex;
        }
    }

    private ResultadoProcessamento reconciliar(OsTransitionedEvento evento) {
        Optional<StatusExecucao> alvo = mapearStatusOs(evento.statusNovo());
        if (alvo.isEmpty()) {
            LOG.infof("OsTransitioned com statusNovo=%s ignorado para a OS %s",
                    evento.statusNovo(), evento.osUuid());
            return ResultadoProcessamento.IGNORADO;
        }

        Optional<Execucao> encontrada = execucaoRepository.buscarPorOsUuid(evento.osUuid());
        if (encontrada.isEmpty()) {
            LOG.warnf("OsTransitioned para OS %s sem execução local; ignorado", evento.osUuid());
            return ResultadoProcessamento.IGNORADO;
        }

        Execucao execucao = encontrada.get();
        Optional<ExecucaoEvento> historico = execucao.aplicarStatus(alvo.get(), OrigemEvento.EVENTO_OS,
                evento.observacao(), instante(evento.occurredAt()));
        if (historico.isEmpty()) {
            LOG.infof("OsTransitioned %s -> %s sem efeito para a OS %s (fora de ordem ou estado terminal)",
                    evento.statusAnterior(), evento.statusNovo(), evento.osUuid());
            return ResultadoProcessamento.IGNORADO;
        }
        execucaoRepository.salvar(execucao);
        eventoRepository.salvar(historico.get());
        return ResultadoProcessamento.PROCESSADO;
    }

    private ResultadoProcessamento confirmarExecucao(OsExecucaoIniciadaEvento evento) {
        Optional<Execucao> encontrada = execucaoRepository.buscarPorOsUuid(evento.osUuid());
        if (encontrada.isEmpty()) {
            LOG.warnf("OSExecucaoIniciada para OS %s sem execução local; ignorado", evento.osUuid());
            return ResultadoProcessamento.IGNORADO;
        }
        Execucao execucao = encontrada.get();
        Optional<ExecucaoEvento> historico = execucao.confirmarExecucaoIniciada(evento.mecanicoUuid(),
                OrigemEvento.EVENTO_OS, evento.observacao(), instante(evento.occurredAt()));
        if (historico.isEmpty()) {
            LOG.infof("OSExecucaoIniciada sem efeito para a OS %s (estado atual %s)",
                    evento.osUuid(), execucao.getStatus());
            return ResultadoProcessamento.IGNORADO;
        }
        execucaoRepository.salvar(execucao);
        eventoRepository.salvar(historico.get());
        return ResultadoProcessamento.PROCESSADO;
    }

    private ResultadoProcessamento confirmarFinalizacao(OsFinalizadaEvento evento) {
        Optional<Execucao> encontrada = execucaoRepository.buscarPorOsUuid(evento.osUuid());
        if (encontrada.isEmpty()) {
            LOG.warnf("OSFinalizada para OS %s sem execução local; ignorado", evento.osUuid());
            return ResultadoProcessamento.IGNORADO;
        }
        Execucao execucao = encontrada.get();
        Optional<ExecucaoEvento> historico = execucao.finalizar(OrigemEvento.EVENTO_OS,
                "Finalização confirmada pelo OS", instante(evento.occurredAt()));
        if (historico.isEmpty()) {
            LOG.infof("OSFinalizada sem efeito para a OS %s (estado atual %s)",
                    evento.osUuid(), execucao.getStatus());
            return ResultadoProcessamento.IGNORADO;
        }
        execucaoRepository.salvar(execucao);
        eventoRepository.salvar(historico.get());
        return ResultadoProcessamento.PROCESSADO;
    }

    private ResultadoProcessamento cancelar(OsCanceladaEvento evento) {
        Optional<Execucao> encontrada = execucaoRepository.buscarPorOsUuid(evento.osUuid());
        if (encontrada.isEmpty()) {
            LOG.warnf("OSCancelada para OS %s sem execução local; ignorado", evento.osUuid());
            return ResultadoProcessamento.IGNORADO;
        }
        Execucao execucao = encontrada.get();
        Optional<ExecucaoEvento> historico = execucao.cancelar(evento.motivo(), OrigemEvento.EVENTO_OS,
                instante(evento.occurredAt()));
        if (historico.isEmpty()) {
            LOG.infof("OSCancelada sem efeito para a OS %s (estado atual %s)",
                    evento.osUuid(), execucao.getStatus());
            return ResultadoProcessamento.IGNORADO;
        }
        execucaoRepository.salvar(execucao);
        eventoRepository.salvar(historico.get());
        return ResultadoProcessamento.PROCESSADO;
    }

    private Optional<StatusExecucao> mapearStatusOs(String statusNovo) {
        if (statusNovo == null || statusNovo.isBlank()) {
            return Optional.empty();
        }
        return switch (statusNovo.trim().toUpperCase(Locale.ROOT)) {
            case "EM_DIAGNOSTICO" -> Optional.of(StatusExecucao.EM_DIAGNOSTICO);
            case "AGUARDANDO_APROVACAO" -> Optional.of(StatusExecucao.AGUARDANDO_APROVACAO);
            case "AGUARDANDO_EXECUCAO", "AGUARDANDO_REPARO" -> Optional.of(StatusExecucao.AGUARDANDO_REPARO);
            case "EM_EXECUCAO", "EM_REPARO" -> Optional.of(StatusExecucao.EM_REPARO);
            case "FINALIZADA" -> Optional.of(StatusExecucao.FINALIZADA);
            case "CANCELADA" -> Optional.of(StatusExecucao.CANCELADA);
            default -> Optional.empty();
        };
    }

    private LocalDateTime instante(LocalDateTime ocorridoEm) {
        return ocorridoEm == null ? relogio.agora() : ocorridoEm;
    }
}
