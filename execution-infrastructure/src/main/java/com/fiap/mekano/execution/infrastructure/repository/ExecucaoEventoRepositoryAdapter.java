package com.fiap.mekano.execution.infrastructure.repository;

import com.fiap.mekano.execution.domain.model.ExecucaoEvento;
import com.fiap.mekano.execution.domain.model.Pagina;
import com.fiap.mekano.execution.domain.port.out.ExecucaoEventoRepositoryPort;
import com.fiap.mekano.execution.infrastructure.entity.ExecucaoEventoEntity;
import com.fiap.mekano.execution.infrastructure.mapper.ExecucaoEventoEntityMapper;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;
import java.util.UUID;

/**
 * Adaptador Panache da porta {@link ExecucaoEventoRepositoryPort}.
 */
@ApplicationScoped
public class ExecucaoEventoRepositoryAdapter implements ExecucaoEventoRepositoryPort {

    private final ExecucaoEventoPanacheRepository repository;
    private final ExecucaoEventoEntityMapper mapper;

    /**
     * Cria o adaptador.
     *
     * @param repository repositório Panache
     * @param mapper     mapper de entidade
     */
    @Inject
    public ExecucaoEventoRepositoryAdapter(ExecucaoEventoPanacheRepository repository,
                                           ExecucaoEventoEntityMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @Override
    public ExecucaoEvento salvar(ExecucaoEvento evento) {
        ExecucaoEventoEntity entity = mapper.toEntity(evento);
        repository.persist(entity);
        repository.flush();
        return mapper.toDomain(entity);
    }

    @Override
    public Pagina<ExecucaoEvento> listarPorOsUuid(UUID osUuid, int page, int size) {
        PanacheQuery<ExecucaoEventoEntity> query = repository.find(
                "osUuid = ?1 order by ocorridoEm desc, id desc", osUuid);
        List<ExecucaoEvento> content = query.page(page, size).list().stream()
                .map(mapper::toDomain)
                .toList();
        long total = repository.count("osUuid", osUuid);
        return new Pagina<>(content, page, size, total);
    }
}
