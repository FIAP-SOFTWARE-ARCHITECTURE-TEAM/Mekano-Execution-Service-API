package com.fiap.mekano.execution.application.service;

import com.fiap.mekano.execution.application.event.ExecucaoFinalizadaPayload;
import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.exception.Messages;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.ExecucaoEvento;
import com.fiap.mekano.execution.domain.model.OrigemEvento;
import com.fiap.mekano.execution.domain.model.OutboxEvent;
import com.fiap.mekano.execution.domain.model.Pagina;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.port.in.ExecucaoUseCase;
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
import com.fiap.mekano.execution.domain.port.out.ExecucaoEventoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.ExecucaoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.MudancaExecucao;
import com.fiap.mekano.execution.domain.port.out.OsClientPort;
import com.fiap.mekano.execution.domain.port.out.OutboxEventPort;
import com.fiap.mekano.execution.domain.port.out.PersistenciaTransacionalPort;
import com.fiap.mekano.execution.domain.port.out.RelogioPort;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;
import com.fiap.mekano.execution.domain.valueobject.StatusOs;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Casos de uso de execução.
 *
 * <p>Cada comando termina em uma única gravação atômica ({@link PersistenciaTransacionalPort}):
 * execução com bloqueio otimista, histórico e, na finalização, o outbox (RN-051, RN-007).</p>
 */
@ApplicationScoped
public class ExecucaoService implements ExecucaoUseCase {

    private static final String MENSAGEM_FINALIZACAO_SOLICITADA =
            "Finalização enviada ao OS Service";

    private final ExecucaoRepositoryPort execucaoRepository;
    private final ExecucaoEventoRepositoryPort eventoRepository;
    private final PersistenciaTransacionalPort persistencia;
    private final RelogioPort relogio;
    private final OsClientPort osClientPort;
    private final OutboxEventPort outboxEventPort;
    private final boolean permitirSimulacao;

    /**
     * Cria o serviço.
     *
     * @param execucaoRepository repositório de leitura de execuções
     * @param eventoRepository   repositório de leitura do histórico
     * @param persistencia       gravação atômica (DynamoDB)
     * @param relogio            relógio de domínio
     * @param osClientPort       porta de integração com o OS Service
     * @param outboxEventPort    porta do outbox de eventos de saída
     * @param permitirSimulacao  guarda de ambiente da simulação de aprovação (RN-015): só dev/teste
     */
    @Inject
    public ExecucaoService(ExecucaoRepositoryPort execucaoRepository,
                           ExecucaoEventoRepositoryPort eventoRepository,
                           PersistenciaTransacionalPort persistencia,
                           RelogioPort relogio,
                           OsClientPort osClientPort,
                           OutboxEventPort outboxEventPort,
                           @ConfigProperty(name = "mekano.execution.permitir-simulacao",
                                   defaultValue = "false") boolean permitirSimulacao) {
        this.execucaoRepository = execucaoRepository;
        this.eventoRepository = eventoRepository;
        this.persistencia = persistencia;
        this.relogio = relogio;
        this.osClientPort = osClientPort;
        this.outboxEventPort = outboxEventPort;
        this.permitirSimulacao = permitirSimulacao;
    }

    @Override
    public ResultadoAdmissao admitir(AdmitirExecucaoCommand comando) {
        if (comando == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("comando"));
        }

        Optional<Execucao> existente = execucaoRepository.buscarPorOsUuid(comando.osUuid());
        if (existente.isPresent()) {
            Execucao execucao = existente.get();
            if (execucao.admissaoCompativel(comando.clienteUuid(), comando.veiculoUuid(),
                    comando.descricaoProblema())) {
                return new ResultadoAdmissao(execucao, false);
            }
            throw AppException.conflito(Messages.osJaAdmitidaDivergente(comando.osUuid()));
        }

        PrioridadeExecucao prioridade = comando.prioridade() == null
                ? PrioridadeExecucao.padrao()
                : PrioridadeExecucao.de(comando.prioridade());

        LocalDateTime agora = relogio.agora();
        Execucao execucao = Execucao.criar(comando.osUuid(), comando.clienteUuid(), comando.veiculoUuid(),
                comando.descricaoProblema(), prioridade, agora);

        persistir(execucao, Optional.of(execucao.eventoAdmissao(OrigemEvento.COMANDO_API,
                comando.observacao(), agora)), agora);
        return new ResultadoAdmissao(execucao, true);
    }

    @Override
    public Execucao alterarPrioridade(AlterarPrioridadeCommand comando) {
        if (comando == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("comando"));
        }
        Execucao execucao = consultar(comando.osUuid());
        LocalDateTime agora = relogio.agora();
        Optional<ExecucaoEvento> evento = execucao.alterarPrioridade(
                PrioridadeExecucao.de(comando.prioridade()), comando.observacao(), agora);
        return evento.isPresent() ? persistir(execucao, evento, agora) : execucao;
    }

    @Override
    public Execucao atribuirMecanico(AtribuirMecanicoCommand comando) {
        if (comando == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("comando"));
        }
        Execucao execucao = consultar(comando.osUuid());
        LocalDateTime agora = relogio.agora();
        Optional<ExecucaoEvento> evento = execucao.atribuirMecanico(
                comando.mecanicoUuid(), comando.observacao(), agora);
        return evento.isPresent() ? persistir(execucao, evento, agora) : execucao;
    }

    @Override
    public Execucao iniciarDiagnostico(IniciarDiagnosticoCommand comando) {
        if (comando == null || comando.osUuid() == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("osUuid"));
        }
        Execucao execucao = consultar(comando.osUuid());
        execucao.validarInicioDiagnostico();

        if (execucao.getStatus() != StatusExecucao.EM_DIAGNOSTICO) {
            solicitarInicioDiagnosticoAoOs(comando.osUuid());
        }

        LocalDateTime agora = relogio.agora();
        Optional<ExecucaoEvento> evento = execucao.iniciarDiagnostico(
                comando.mecanicoUuid(), comando.observacao(), agora);
        return evento.isPresent() ? persistir(execucao, evento, agora) : execucao;
    }

    @Override
    public Execucao finalizarDiagnostico(FinalizarDiagnosticoCommand comando) {
        if (comando == null || comando.osUuid() == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("osUuid"));
        }
        if (comando.descricao() == null || comando.descricao().isBlank()) {
            throw AppException.requisicaoInvalida(Messages.diagnosticoSemDescricao());
        }
        Execucao execucao = consultar(comando.osUuid());
        execucao.validarFinalizacaoDiagnostico();

        solicitarFinalizacaoDiagnosticoAoOs(comando);

        LocalDateTime agora = relogio.agora();
        Optional<ExecucaoEvento> evento = execucao.finalizarDiagnostico(
                comando.descricao(), comando.itens(), comando.observacao(), agora);
        return evento.isPresent() ? persistir(execucao, evento, agora) : execucao;
    }

    @Override
    public Execucao simularAprovacao(SimularAprovacaoCommand comando) {
        if (comando == null || comando.osUuid() == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("osUuid"));
        }
        if (!permitirSimulacao) {
            throw AppException.proibido(Messages.simulacaoDesabilitada());
        }
        Execucao execucao = consultar(comando.osUuid());
        LocalDateTime agora = relogio.agora();
        Optional<ExecucaoEvento> evento = execucao.simularAprovacao(comando.observacao(), agora);
        return persistir(execucao, evento, agora);
    }

    @Override
    public Execucao iniciarReparo(IniciarReparoCommand comando) {
        if (comando == null || comando.osUuid() == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("osUuid"));
        }
        if (comando.mecanicoUuid() == null) {
            throw AppException.requisicaoInvalida(Messages.mecanicoObrigatorio());
        }
        Execucao execucao = consultar(comando.osUuid());
        execucao.validarInicioReparo();

        if (execucao.getStatus() != StatusExecucao.EM_REPARO) {
            solicitarInicioReparoAoOs(comando);
        }

        LocalDateTime agora = relogio.agora();
        Optional<ExecucaoEvento> evento = execucao.iniciarReparo(
                comando.mecanicoUuid(), comando.observacao(), agora);
        return evento.isPresent() ? persistir(execucao, evento, agora) : execucao;
    }

    /**
     * Pausa interna da execução (RN-057): não publica evento para a OS; o tempo pausado continua
     * contado no tempo médio. Fora de {@code EM_DIAGNOSTICO} e {@code EM_REPARO} responde 409
     * (ERR-066), inclusive quando já está pausada.
     */
    @Override
    public Execucao pausar(PausarExecucaoCommand comando) {
        if (comando == null || comando.osUuid() == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("osUuid"));
        }
        Execucao execucao = consultar(comando.osUuid());
        LocalDateTime agora = relogio.agora();
        Optional<ExecucaoEvento> evento = execucao.pausar(comando.motivo(), agora);
        return persistir(execucao, evento, agora);
    }

    @Override
    public Execucao retomar(RetomarExecucaoCommand comando) {
        if (comando == null || comando.osUuid() == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("osUuid"));
        }
        Execucao execucao = consultar(comando.osUuid());
        LocalDateTime agora = relogio.agora();
        Optional<ExecucaoEvento> evento = execucao.retomar(comando.observacao(), agora);
        return persistir(execucao, evento, agora);
    }

    /**
     * Finaliza a execução: leva a {@code FINALIZACAO_SOLICITADA} e grava o
     * {@code ExecucaoFinalizada} v1.0 no outbox na mesma transação (RN-007).
     */
    @Override
    public ResultadoFinalizacao finalizar(FinalizarExecucaoCommand comando) {
        if (comando == null || comando.osUuid() == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("osUuid"));
        }
        Execucao execucao = consultar(comando.osUuid());
        LocalDateTime agora = relogio.agora();

        Optional<ExecucaoEvento> evento = execucao.solicitarFinalizacao(comando.observacao(), agora);
        UUID eventId = UUID.randomUUID();
        execucao.registrarFinalizacaoEventId(eventId);
        OutboxEvent saida = novoEventoDeFinalizacao(execucao, eventId, comando.observacao(), agora);

        persistencia.gravar(MudancaExecucao.comando(execucao, evento.stream().toList(),
                List.of(saida), agora));
        return new ResultadoFinalizacao(execucao, eventId, MENSAGEM_FINALIZACAO_SOLICITADA);
    }

    /**
     * Reenvia a finalização a partir de {@code FALHA_FINALIZACAO} ou
     * {@code FINALIZACAO_SOLICITADA}, preservando o mesmo {@code eventId} (RN-008).
     */
    @Override
    public ResultadoFinalizacao reprocessarFinalizacao(ReprocessarFinalizacaoCommand comando) {
        if (comando == null || comando.osUuid() == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("osUuid"));
        }
        Execucao execucao = consultar(comando.osUuid());
        LocalDateTime agora = relogio.agora();

        Optional<ExecucaoEvento> evento = execucao.reprocessarFinalizacao(comando.observacao(), agora);
        UUID eventId = execucao.getFinalizacaoEventId();
        boolean existeNoOutbox = eventId != null && outboxEventPort.buscarPorEventId(eventId).isPresent();

        if (existeNoOutbox) {
            // execução, histórico e reenfileiramento do outbox na mesma TransactWriteItems (RN-051)
            persistencia.gravar(MudancaExecucao.comReenfileiramento(
                    evento.isPresent() ? execucao : null, evento.stream().toList(), eventId, agora));
        } else {
            UUID efetivo = eventId == null ? UUID.randomUUID() : eventId;
            execucao.registrarFinalizacaoEventId(efetivo);
            OutboxEvent saida = novoEventoDeFinalizacao(execucao, efetivo, comando.observacao(), agora);
            persistencia.gravar(MudancaExecucao.comando(execucao, evento.stream().toList(),
                    List.of(saida), agora));
            eventId = efetivo;
        }
        return new ResultadoFinalizacao(execucao, eventId, MENSAGEM_FINALIZACAO_SOLICITADA);
    }

    private OutboxEvent novoEventoDeFinalizacao(Execucao execucao,
                                                UUID eventId,
                                                String observacao,
                                                LocalDateTime agora) {
        String payload = ExecucaoFinalizadaPayload
                .de(execucao, eventId, observacao, agora)
                .toJson();
        return OutboxEvent.pendente(eventId, execucao.getOsUuid(),
                ExecucaoFinalizadaPayload.EVENT_TYPE, payload, agora);
    }

    private Execucao persistir(Execucao execucao, Optional<ExecucaoEvento> evento, LocalDateTime agora) {
        persistencia.gravar(MudancaExecucao.comando(execucao, evento.stream().toList(), List.of(), agora));
        return execucao;
    }

    private void solicitarInicioReparoAoOs(IniciarReparoCommand comando) {
        try {
            osClientPort.iniciarExecucao(comando.osUuid(), comando.mecanicoUuid(),
                    comando.observacao());
        } catch (AppException ex) {
            if (ex.getStatus() != 409) {
                throw ex;
            }
            StatusOs status = osClientPort.consultarStatus(comando.osUuid());
            if (!status.estaEm("EM_EXECUCAO") && !status.estaEm("EM_REPARO")) {
                throw AppException.transicaoInvalida(
                        Messages.transicaoOsInvalida(comando.osUuid(), status.status()));
            }
        }
    }

    private void solicitarInicioDiagnosticoAoOs(UUID osUuid) {
        try {
            osClientPort.iniciarDiagnostico(osUuid);
        } catch (AppException ex) {
            if (ex.getStatus() != 409) {
                throw ex;
            }
            StatusOs status = osClientPort.consultarStatus(osUuid);
            if (!status.estaEm("EM_DIAGNOSTICO")) {
                throw AppException.transicaoInvalida(Messages.transicaoOsInvalida(osUuid, status.status()));
            }
        }
    }

    private void solicitarFinalizacaoDiagnosticoAoOs(FinalizarDiagnosticoCommand comando) {
        try {
            osClientPort.finalizarDiagnostico(comando.osUuid(), comando.descricao(), comando.itens());
        } catch (AppException ex) {
            if (ex.getStatus() != 409) {
                throw ex;
            }
            StatusOs status = osClientPort.consultarStatus(comando.osUuid());
            if (!status.estaEm("AGUARDANDO_APROVACAO")) {
                throw AppException.transicaoInvalida(
                        Messages.transicaoOsInvalida(comando.osUuid(), status.status()));
            }
        }
    }

    @Override
    public Execucao consultar(UUID osUuid) {
        if (osUuid == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("osUuid"));
        }
        return execucaoRepository.buscarPorOsUuid(osUuid)
                .orElseThrow(() -> AppException.naoEncontrado(Messages.execucaoNaoEncontrada(osUuid)));
    }

    @Override
    public Pagina<Execucao> listar(FiltroExecucao filtro) {
        return execucaoRepository.listar(filtro);
    }

    @Override
    public Pagina<ExecucaoEvento> historico(UUID osUuid, int page, int size) {
        consultar(osUuid);
        return eventoRepository.listarPorOsUuid(osUuid, page, size);
    }
}
