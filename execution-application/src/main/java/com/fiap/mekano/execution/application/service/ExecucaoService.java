package com.fiap.mekano.execution.application.service;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.exception.Messages;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.ExecucaoEvento;
import com.fiap.mekano.execution.domain.model.OrigemEvento;
import com.fiap.mekano.execution.domain.model.Pagina;
import com.fiap.mekano.execution.domain.port.in.ExecucaoUseCase;
import com.fiap.mekano.execution.domain.port.in.command.AdmitirExecucaoCommand;
import com.fiap.mekano.execution.domain.port.in.command.AlterarPrioridadeCommand;
import com.fiap.mekano.execution.domain.port.in.command.AtribuirMecanicoCommand;
import com.fiap.mekano.execution.domain.port.in.query.FiltroExecucao;
import com.fiap.mekano.execution.domain.port.in.query.ResultadoAdmissao;
import com.fiap.mekano.execution.domain.port.out.ExecucaoEventoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.ExecucaoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.RelogioPort;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Casos de uso de execução.
 */
@ApplicationScoped
public class ExecucaoService implements ExecucaoUseCase {

    private final ExecucaoRepositoryPort execucaoRepository;
    private final ExecucaoEventoRepositoryPort eventoRepository;
    private final RelogioPort relogio;

    /**
     * Cria o serviço.
     *
     * @param execucaoRepository repositório de execuções
     * @param eventoRepository   repositório de histórico
     * @param relogio            relógio de domínio
     */
    @Inject
    public ExecucaoService(ExecucaoRepositoryPort execucaoRepository,
                           ExecucaoEventoRepositoryPort eventoRepository,
                           RelogioPort relogio) {
        this.execucaoRepository = execucaoRepository;
        this.eventoRepository = eventoRepository;
        this.relogio = relogio;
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
