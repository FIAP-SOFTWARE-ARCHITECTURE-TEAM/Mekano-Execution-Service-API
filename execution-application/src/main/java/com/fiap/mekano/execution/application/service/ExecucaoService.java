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
import com.fiap.mekano.execution.domain.port.out.OsClientPort;
import com.fiap.mekano.execution.domain.port.out.OutboxEventPort;
import com.fiap.mekano.execution.domain.port.out.RelogioPort;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;
import com.fiap.mekano.execution.domain.valueobject.StatusOs;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Casos de uso de execução.
 */
@ApplicationScoped
public class ExecucaoService implements ExecucaoUseCase {

    private static final String MENSAGEM_FINALIZACAO_SOLICITADA =
            "Finalização enviada ao OS Service";

    private final ExecucaoRepositoryPort execucaoRepository;
    private final ExecucaoEventoRepositoryPort eventoRepository;
    private final RelogioPort relogio;
    private final OsClientPort osClientPort;
    private final OutboxEventPort outboxEventPort;
    private final boolean permitirSimulacao;

    /**
     * Cria o serviço.
     *
     * @param execucaoRepository repositório de execuções
     * @param eventoRepository   repositório de histórico
     * @param relogio            relógio de domínio
     * @param osClientPort       porta de integração com o OS Service
     * @param outboxEventPort    porta do outbox de eventos de saída
     * @param permitirSimulacao  flag de simulação de aprovação (dev/test)
     */
    @Inject
    public ExecucaoService(ExecucaoRepositoryPort execucaoRepository,
                           ExecucaoEventoRepositoryPort eventoRepository,
                           RelogioPort relogio,
                           OsClientPort osClientPort,
                           OutboxEventPort outboxEventPort,
                           @ConfigProperty(name = "mekano.execution.permitir-simulacao",
                                   defaultValue = "true") boolean permitirSimulacao) {
        this.execucaoRepository = execucaoRepository;
        this.eventoRepository = eventoRepository;
        this.relogio = relogio;
        this.osClientPort = osClientPort;
        this.outboxEventPort = outboxEventPort;
        this.permitirSimulacao = permitirSimulacao;
    }

    @Override
    @Transactional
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

        Execucao salva = execucaoRepository.salvar(execucao);
        eventoRepository.salvar(salva.eventoAdmissao(OrigemEvento.COMANDO_API, comando.observacao(), agora));
        return new ResultadoAdmissao(salva, true);
    }

    @Override
    @Transactional
    public Execucao alterarPrioridade(AlterarPrioridadeCommand comando) {
        if (comando == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("comando"));
        }
        Execucao execucao = consultar(comando.osUuid());
        Optional<ExecucaoEvento> evento = execucao.alterarPrioridade(
                PrioridadeExecucao.de(comando.prioridade()), comando.observacao(), relogio.agora());
        Execucao salva = execucaoRepository.salvar(execucao);
        evento.ifPresent(eventoRepository::salvar);
        return salva;
    }

    @Override
    @Transactional
    public Execucao atribuirMecanico(AtribuirMecanicoCommand comando) {
        if (comando == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("comando"));
        }
        Execucao execucao = consultar(comando.osUuid());
        Optional<ExecucaoEvento> evento = execucao.atribuirMecanico(
                comando.mecanicoUuid(), comando.observacao(), relogio.agora());
        Execucao salva = execucaoRepository.salvar(execucao);
        evento.ifPresent(eventoRepository::salvar);
        return salva;
    }

    @Override
    @Transactional
    public Execucao iniciarDiagnostico(IniciarDiagnosticoCommand comando) {
        if (comando == null || comando.osUuid() == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("osUuid"));
        }
        Execucao execucao = consultar(comando.osUuid());
        execucao.validarInicioDiagnostico();

        if (execucao.getStatus() != StatusExecucao.EM_DIAGNOSTICO) {
            solicitarInicioDiagnosticoAoOs(comando.osUuid());
        }

        Optional<ExecucaoEvento> evento = execucao.iniciarDiagnostico(
                comando.mecanicoUuid(), comando.observacao(), relogio.agora());
        Execucao salva = execucaoRepository.salvar(execucao);
        evento.ifPresent(eventoRepository::salvar);
        return salva;
    }

    @Override
    @Transactional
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

        Optional<ExecucaoEvento> evento = execucao.finalizarDiagnostico(
                comando.descricao(), comando.itens(), comando.observacao(), relogio.agora());
        Execucao salva = execucaoRepository.salvar(execucao);
        evento.ifPresent(eventoRepository::salvar);
        return salva;
    }

    @Override
    @Transactional
    public Execucao simularAprovacao(SimularAprovacaoCommand comando) {
        if (comando == null || comando.osUuid() == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("osUuid"));
        }
        if (!permitirSimulacao) {
            throw AppException.proibido(Messages.simulacaoDesabilitada());
        }
        Execucao execucao = consultar(comando.osUuid());
        Optional<ExecucaoEvento> evento = execucao.simularAprovacao(
                comando.observacao(), relogio.agora());
        Execucao salva = execucaoRepository.salvar(execucao);
        evento.ifPresent(eventoRepository::salvar);
        return salva;
    }

    @Override
    @Transactional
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
        Execucao salva = execucaoRepository.salvar(execucao);
        evento.ifPresent(eventoRepository::salvar);
        return salva;
    }

    @Override
    @Transactional
    public Execucao pausar(PausarExecucaoCommand comando) {
        if (comando == null || comando.osUuid() == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("osUuid"));
        }
        Execucao execucao = consultar(comando.osUuid());
        if (execucao.getStatus() == StatusExecucao.PAUSADA) {
            return execucao;
        }
        LocalDateTime agora = relogio.agora();
        Optional<ExecucaoEvento> evento = execucao.pausar(comando.motivo(), agora);
        Execucao salva = execucaoRepository.salvar(execucao);
        evento.ifPresent(eventoRepository::salvar);
        return salva;
    }

    @Override
    @Transactional
    public Execucao retomar(RetomarExecucaoCommand comando) {
        if (comando == null || comando.osUuid() == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("osUuid"));
        }
        Execucao execucao = consultar(comando.osUuid());
        LocalDateTime agora = relogio.agora();
        Optional<ExecucaoEvento> evento = execucao.retomar(comando.observacao(), agora);
        Execucao salva = execucaoRepository.salvar(execucao);
        evento.ifPresent(eventoRepository::salvar);
        return salva;
    }

    @Override
    @Transactional
    public ResultadoFinalizacao finalizar(FinalizarExecucaoCommand comando) {
        if (comando == null || comando.osUuid() == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("osUuid"));
        }
        Execucao execucao = consultar(comando.osUuid());
        LocalDateTime agora = relogio.agora();

        Optional<ExecucaoEvento> evento = execucao.solicitarFinalizacao(
                comando.observacao(), agora);
        Execucao salva = execucaoRepository.salvar(execucao);
        evento.ifPresent(eventoRepository::salvar);

        UUID eventId = UUID.randomUUID();
        gravarNoOutbox(salva, eventId, comando.observacao(), agora);
        return new ResultadoFinalizacao(salva, eventId, MENSAGEM_FINALIZACAO_SOLICITADA);
    }

    @Override
    @Transactional
    public ResultadoFinalizacao reprocessarFinalizacao(ReprocessarFinalizacaoCommand comando) {
        if (comando == null || comando.osUuid() == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("osUuid"));
        }
        Execucao execucao = consultar(comando.osUuid());
        LocalDateTime agora = relogio.agora();

        Optional<ExecucaoEvento> evento = execucao.reprocessarFinalizacao(
                comando.observacao(), agora);
        Execucao salva = execucaoRepository.salvar(execucao);
        evento.ifPresent(eventoRepository::salvar);

        Optional<OutboxEvent> anterior = outboxEventPort.buscarUltimoPorAggregateETipo(
                salva.getOsUuid(), ExecucaoFinalizadaPayload.EVENT_TYPE);
        UUID eventId;
        if (anterior.isPresent()) {
            eventId = anterior.get().eventId();
            outboxEventPort.reenfileirar(eventId, agora);
        } else {
            eventId = UUID.randomUUID();
            gravarNoOutbox(salva, eventId, comando.observacao(), agora);
        }
        return new ResultadoFinalizacao(salva, eventId, MENSAGEM_FINALIZACAO_SOLICITADA);
    }

    private void gravarNoOutbox(Execucao execucao,
                                UUID eventId,
                                String observacao,
                                LocalDateTime agora) {
        String payload = ExecucaoFinalizadaPayload
                .de(execucao, eventId, observacao, agora)
                .toJson();
        outboxEventPort.salvar(OutboxEvent.pendente(eventId, execucao.getOsUuid(),
                ExecucaoFinalizadaPayload.EVENT_TYPE, payload, agora));
    }

    private void solicitarInicioReparoAoOs(IniciarReparoCommand comando) {
        try {
            osClientPort.iniciarExecucao(comando.osUuid(), comando.mecanicoUuid(),
                    comando.observacao());
        } catch (AppException ex) {
            if (ex.getStatus() != 422) {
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
            if (ex.getStatus() != 422) {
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
            if (ex.getStatus() != 422) {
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
