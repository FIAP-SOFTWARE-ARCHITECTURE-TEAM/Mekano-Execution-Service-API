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
import com.fiap.mekano.execution.domain.port.in.ProcessarEventoOsUseCase;
import com.fiap.mekano.execution.domain.port.in.ResultadoProcessamento;
import com.fiap.mekano.execution.domain.port.out.ExecucaoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.MudancaExecucao;
import com.fiap.mekano.execution.domain.port.out.PersistenciaTransacionalPort;
import com.fiap.mekano.execution.domain.port.out.ProcessedEventPort;
import com.fiap.mekano.execution.domain.port.out.RelogioPort;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Processa os eventos inbound do OS com idempotência por {@code eventId}.
 *
 * <p>O evento é verificado antes do processamento e a marca de {@code processed_events} é gravada
 * na mesma {@code TransactWriteItems} da mudança de estado; em erro nada é gravado e a mensagem é
 * reentregue pelo SQS (RN-051, RN-049).</p>
 */
@ApplicationScoped
public class OsEventService implements ProcessarEventoOsUseCase {

    private static final Logger LOG = Logger.getLogger(OsEventService.class);

    private static final String AGUARDANDO_EXECUCAO = "AGUARDANDO_EXECUCAO";
    private static final String AGUARDANDO_APROVACAO = "AGUARDANDO_APROVACAO";
    private static final String FINALIZADA = "FINALIZADA";

    private final ExecucaoRepositoryPort execucaoRepository;
    private final PersistenciaTransacionalPort persistencia;
    private final ProcessedEventPort processedEventPort;
    private final RelogioPort relogio;

    /**
     * Cria o serviço.
     *
     * @param execucaoRepository repositório de leitura de execuções
     * @param persistencia       gravação atômica
     * @param processedEventPort porta de consulta da idempotência
     * @param relogio            relógio de domínio
     */
    @Inject
    public OsEventService(ExecucaoRepositoryPort execucaoRepository,
                          PersistenciaTransacionalPort persistencia,
                          ProcessedEventPort processedEventPort,
                          RelogioPort relogio) {
        this.execucaoRepository = execucaoRepository;
        this.persistencia = persistencia;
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

        Efeito efeito = despachar(evento);
        MudancaExecucao mudanca = new MudancaExecucao(efeito.execucao(), efeito.historico(), List.of(),
                new MudancaExecucao.EventoProcessado(eventId, evento.tipo()), relogio.agora());
        try {
            persistencia.gravar(mudanca);
        } catch (AppException ex) {
            if (processedEventPort.jaProcessado(eventId)) {
                LOG.infof("Evento %s (%s) processado em paralelo; ignorando duplicidade",
                        eventId, evento.tipo());
                return ResultadoProcessamento.DUPLICADO;
            }
            throw ex;
        }
        return efeito.resultado();
    }

    private Efeito despachar(EventoOs evento) {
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
            LOG.infof("Evento %s sem handler no Execution; ignorado e marcado como processado",
                    evento.tipo());
            return Efeito.ignorado();
        }
        LOG.warnf("Tipo de evento não mapeado: %s", evento.tipo());
        return Efeito.ignorado();
    }

    private Efeito admitir(OrdemDeServicoCriadaEvento evento) {
        Optional<Execucao> existente = execucaoRepository.buscarPorOsUuid(evento.osUuid());
        if (existente.isPresent()) {
            if (!existente.get().admissaoCompativel(evento.clienteUuid(), evento.veiculoUuid(),
                    evento.descricaoProblema())) {
                LOG.warnf("OS %s já admitida com dados divergentes; evento %s marcado como processado",
                        evento.osUuid(), evento.eventId());
            }
            return Efeito.ignorado();
        }
        LocalDateTime agora = instante(evento.occurredAt());
        Execucao execucao = Execucao.criar(evento.osUuid(), evento.clienteUuid(), evento.veiculoUuid(),
                evento.descricaoProblema(), PrioridadeExecucao.padrao(), agora);
        return Efeito.processado(execucao,
                execucao.eventoAdmissao(OrigemEvento.EVENTO_OS, null, agora));
    }

    private Efeito reconciliar(OsTransitionedEvento evento) {
        Optional<Execucao> encontrada = execucaoRepository.buscarPorOsUuid(evento.osUuid());
        String anterior = normalizar(evento.statusAnterior());
        String novo = normalizar(evento.statusNovo());

        boolean voltaParaAprovacao = AGUARDANDO_EXECUCAO.equals(anterior) && AGUARDANDO_APROVACAO.equals(novo);
        boolean reaberturaPorCobranca = FINALIZADA.equals(anterior)
                && ("EM_EXECUCAO".equals(novo) || "EM_REPARO".equals(novo));
        Optional<StatusExecucao> alvo = mapearStatusOs(novo);

        if (!voltaParaAprovacao && !reaberturaPorCobranca && alvo.isEmpty()) {
            LOG.infof("OsTransitioned com statusNovo=%s ignorado para a OS %s",
                    evento.statusNovo(), evento.osUuid());
            return Efeito.ignorado();
        }
        if (encontrada.isEmpty()) {
            LOG.warnf("OsTransitioned para OS %s sem execução local; ignorado", evento.osUuid());
            return Efeito.ignorado();
        }

        Execucao execucao = encontrada.get();
        LocalDateTime agora = instante(evento.occurredAt());
        Optional<ExecucaoEvento> historico;
        if (voltaParaAprovacao) {
            // RN-043: a OS sai da fila ao voltar a Aguardando aprovação; é recriada na reaprovação.
            historico = execucao.retirarDaFilaPorRecusaDeReserva(OrigemEvento.RECONCILIACAO,
                    evento.observacao(), agora);
        } else if (reaberturaPorCobranca) {
            // RN-014: falha de cobrança reabre a execução em EM_REPARO e a devolve à fila.
            historico = execucao.reabrirPorFalhaDeCobranca(OrigemEvento.RECONCILIACAO,
                    evento.observacao(), agora);
        } else {
            OrigemEvento origem = AGUARDANDO_APROVACAO.equals(anterior) && AGUARDANDO_EXECUCAO.equals(novo)
                    ? OrigemEvento.RECONCILIACAO
                    : OrigemEvento.EVENTO_OS;
            historico = execucao.aplicarStatus(alvo.orElseThrow(), origem, evento.observacao(), agora);
        }
        if (historico.isEmpty()) {
            LOG.infof("OsTransitioned %s -> %s sem efeito para a OS %s (fora de ordem ou estado terminal)",
                    evento.statusAnterior(), evento.statusNovo(), evento.osUuid());
            return Efeito.ignorado();
        }
        return Efeito.processado(execucao, historico.get());
    }

    private Efeito confirmarExecucao(OsExecucaoIniciadaEvento evento) {
        Optional<Execucao> encontrada = execucaoRepository.buscarPorOsUuid(evento.osUuid());
        if (encontrada.isEmpty()) {
            LOG.warnf("OSExecucaoIniciada para OS %s sem execução local; ignorado", evento.osUuid());
            return Efeito.ignorado();
        }
        Execucao execucao = encontrada.get();
        Optional<ExecucaoEvento> historico = execucao.confirmarExecucaoIniciada(evento.mecanicoUuid(),
                OrigemEvento.EVENTO_OS, evento.observacao(), instante(evento.occurredAt()));
        if (historico.isEmpty()) {
            LOG.infof("OSExecucaoIniciada sem efeito para a OS %s (estado atual %s)",
                    evento.osUuid(), execucao.getStatus());
            return Efeito.ignorado();
        }
        return Efeito.processado(execucao, historico.get());
    }

    private Efeito confirmarFinalizacao(OsFinalizadaEvento evento) {
        Optional<Execucao> encontrada = execucaoRepository.buscarPorOsUuid(evento.osUuid());
        if (encontrada.isEmpty()) {
            LOG.warnf("OSFinalizada para OS %s sem execução local; ignorado", evento.osUuid());
            return Efeito.ignorado();
        }
        Execucao execucao = encontrada.get();
        Optional<ExecucaoEvento> historico = execucao.finalizar(OrigemEvento.EVENTO_OS,
                "Finalização confirmada pelo OS", instante(evento.occurredAt()));
        if (historico.isEmpty()) {
            LOG.infof("OSFinalizada sem efeito para a OS %s (estado atual %s)",
                    evento.osUuid(), execucao.getStatus());
            return Efeito.ignorado();
        }
        return Efeito.processado(execucao, historico.get());
    }

    /**
     * Encerra a execução ao consumir {@code OSCancelada} (RN-009): vai a {@code CANCELADA}, sai da
     * fila e grava o histórico com origem {@code EVENTO_OS}.
     */
    private Efeito cancelar(OsCanceladaEvento evento) {
        Optional<Execucao> encontrada = execucaoRepository.buscarPorOsUuid(evento.osUuid());
        if (encontrada.isEmpty()) {
            LOG.warnf("OSCancelada para OS %s sem execução local; ignorado", evento.osUuid());
            return Efeito.ignorado();
        }
        Execucao execucao = encontrada.get();
        Optional<ExecucaoEvento> historico = execucao.cancelar(evento.motivo(), OrigemEvento.EVENTO_OS,
                instante(evento.occurredAt()));
        if (historico.isEmpty()) {
            LOG.infof("OSCancelada sem efeito para a OS %s (estado atual %s)",
                    evento.osUuid(), execucao.getStatus());
            return Efeito.ignorado();
        }
        return Efeito.processado(execucao, historico.get());
    }

    private Optional<StatusExecucao> mapearStatusOs(String statusNovo) {
        if (statusNovo == null || statusNovo.isBlank()) {
            return Optional.empty();
        }
        return switch (statusNovo) {
            case "EM_DIAGNOSTICO" -> Optional.of(StatusExecucao.EM_DIAGNOSTICO);
            case AGUARDANDO_APROVACAO -> Optional.of(StatusExecucao.AGUARDANDO_APROVACAO);
            case AGUARDANDO_EXECUCAO, "AGUARDANDO_REPARO" -> Optional.of(StatusExecucao.AGUARDANDO_REPARO);
            case "EM_EXECUCAO", "EM_REPARO" -> Optional.of(StatusExecucao.EM_REPARO);
            case FINALIZADA -> Optional.of(StatusExecucao.FINALIZADA);
            case "CANCELADA" -> Optional.of(StatusExecucao.CANCELADA);
            default -> Optional.empty();
        };
    }

    private String normalizar(String status) {
        return status == null ? null : status.trim().toUpperCase(Locale.ROOT);
    }

    private LocalDateTime instante(LocalDateTime ocorridoEm) {
        return ocorridoEm == null ? relogio.agora() : ocorridoEm;
    }

    /** Efeito de um evento: a execução alterada, o histórico gerado e o resultado informado. */
    private record Efeito(ResultadoProcessamento resultado, Execucao execucao, List<ExecucaoEvento> historico) {

        static Efeito ignorado() {
            return new Efeito(ResultadoProcessamento.IGNORADO, null, List.of());
        }

        static Efeito processado(Execucao execucao, ExecucaoEvento historico) {
            return new Efeito(ResultadoProcessamento.PROCESSADO, execucao, List.of(historico));
        }
    }
}
