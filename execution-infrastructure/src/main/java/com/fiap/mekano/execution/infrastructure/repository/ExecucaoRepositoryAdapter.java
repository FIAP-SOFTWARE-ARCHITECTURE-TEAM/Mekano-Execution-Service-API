package com.fiap.mekano.execution.infrastructure.repository;

import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.Pagina;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.port.in.query.FiltroExecucao;
import com.fiap.mekano.execution.domain.port.in.query.FiltroFila;
import com.fiap.mekano.execution.domain.port.out.ExecucaoRepositoryPort;
import com.fiap.mekano.execution.infrastructure.entity.ExecucaoEntity;
import com.fiap.mekano.execution.infrastructure.mapper.ExecucaoEntityMapper;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Adaptador Panache da porta {@link ExecucaoRepositoryPort}.
 */
@ApplicationScoped
public class ExecucaoRepositoryAdapter implements ExecucaoRepositoryPort {

    private static final List<StatusExecucao> STATUS_FILA =
            List.of(StatusExecucao.AGUARDANDO_DIAGNOSTICO, StatusExecucao.AGUARDANDO_REPARO);

    private static final String ORDER_FILA = " order by e.prioridade asc, e.entrouEm asc, e.id asc";
    private static final String ORDER_LISTAGEM = " order by e.entrouEm desc, e.id desc";

    private final ExecucaoPanacheRepository repository;
    private final ExecucaoEntityMapper mapper;

    /**
     * Cria o adaptador.
     *
     * @param repository repositório Panache
     * @param mapper     mapper de entidade
     */
    @Inject
    public ExecucaoRepositoryAdapter(ExecucaoPanacheRepository repository, ExecucaoEntityMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @Override
    public Execucao salvar(Execucao execucao) {
        ExecucaoEntity entity = mapper.toEntity(execucao);
        if (entity.getId() == null) {
            repository.persist(entity);
        } else {
            entity = repository.getEntityManager().merge(entity);
        }
        repository.flush();
        return mapper.toDomain(entity);
    }

    @Override
    public Optional<Execucao> buscarPorOsUuid(UUID osUuid) {
        return repository.find("osUuid", osUuid).firstResultOptional().map(mapper::toDomain);
    }

    @Override
    public Optional<Execucao> buscarPorUuid(UUID uuid) {
        return repository.find("uuid", uuid).firstResultOptional().map(mapper::toDomain);
    }

    @Override
    public boolean existePorOsUuid(UUID osUuid) {
        return repository.count("osUuid", osUuid) > 0;
    }

    @Override
    public Pagina<Execucao> listar(FiltroExecucao filtro) {
        FiltroExecucao aplicado = filtro == null
                ? new FiltroExecucao(null, null, null, 0, 20)
                : filtro;

        Map<String, Object> params = new HashMap<>();
        String where = montarWhereExecucao(aplicado, params);

        PanacheQuery<ExecucaoEntity> query = repository.find("from ExecucaoEntity e where " + where
                + ORDER_LISTAGEM, params);
        long total = query.count();
        List<Execucao> content = query.page(aplicado.page(), aplicado.size()).list().stream()
                .map(mapper::toDomain)
                .toList();
        return new Pagina<>(content, aplicado.page(), aplicado.size(), total);
    }

    @Override
    public List<Execucao> listarFila(FiltroFila filtro) {
        FiltroFila aplicado = filtro == null
                ? new FiltroFila(null, null, null, null, 0, 20)
                : filtro;
        Map<String, Object> params = new HashMap<>();
        String where = montarWhereFila(aplicado, params);
        PanacheQuery<ExecucaoEntity> query = repository.find("from ExecucaoEntity e where " + where
                + ORDER_FILA, params);
        return query.page(aplicado.page(), aplicado.size()).list().stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    public long contarFila(FiltroFila filtro) {
        FiltroFila aplicado = filtro == null
                ? new FiltroFila(null, null, null, null, 0, 20)
                : filtro;
        Map<String, Object> params = new HashMap<>();
        String where = montarWhereFila(aplicado, params);
        return repository.find("from ExecucaoEntity e where " + where, params).count();
    }

    @Override
    public long contarAntesNaFila(FaseExecucao fase, int prioridade, LocalDateTime entrouEm, Long id) {
        String query = "fase = ?1 and status in ?2 and (prioridade < ?3"
                + " or (prioridade = ?3 and (entrouEm < ?4 or (entrouEm = ?4 and id < ?5))))";
        return repository.count(query, fase, STATUS_FILA, prioridade, entrouEm, id);
    }

    @Override
    public List<Execucao> listarPorStatuses(List<StatusExecucao> statuses, int limite) {
        if (statuses == null || statuses.isEmpty()) {
            return List.of();
        }
        return repository.find("from ExecucaoEntity e where e.status in ?1"
                        + " order by e.entrouEm asc, e.id asc", statuses)
                .page(0, Math.max(1, limite))
                .list()
                .stream()
                .map(mapper::toDomain)
                .toList();
    }

    private String montarWhereExecucao(FiltroExecucao filtro, Map<String, Object> params) {
        StringBuilder where = new StringBuilder("1 = 1");
        if (filtro.status() != null) {
            where.append(" and e.status = :status");
            params.put("status", filtro.status());
        }
        if (filtro.fase() != null) {
            where.append(" and e.fase = :fase");
            params.put("fase", filtro.fase());
        }
        if (filtro.mecanicoUuid() != null) {
            where.append(" and e.mecanicoUuid = :mecanicoUuid");
            params.put("mecanicoUuid", filtro.mecanicoUuid());
        }
        return where.toString();
    }

    private String montarWhereFila(FiltroFila filtro, Map<String, Object> params) {
        FiltroFila aplicado = filtro == null
                ? new FiltroFila(null, null, null, null, 0, 20)
                : filtro;

        StringBuilder where = new StringBuilder("e.status in :statusFila");
        params.put("statusFila", STATUS_FILA);

        if (aplicado.fase() != null) {
            where.append(" and e.fase = :fase");
            params.put("fase", aplicado.fase());
        }
        if (aplicado.status() != null) {
            where.append(" and e.status = :status");
            params.put("status", aplicado.status());
        }
        if (aplicado.mecanicoUuid() != null) {
            where.append(" and e.mecanicoUuid = :mecanicoUuid");
            params.put("mecanicoUuid", aplicado.mecanicoUuid());
        }
        if (aplicado.prioridade() != null) {
            where.append(" and e.prioridade = :prioridade");
            params.put("prioridade", aplicado.prioridade());
        }
        return where.toString();
    }
}
