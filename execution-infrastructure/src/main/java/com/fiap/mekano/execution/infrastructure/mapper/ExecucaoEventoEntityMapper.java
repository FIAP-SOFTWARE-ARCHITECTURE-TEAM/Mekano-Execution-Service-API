package com.fiap.mekano.execution.infrastructure.mapper;

import com.fiap.mekano.execution.domain.model.ExecucaoEvento;
import com.fiap.mekano.execution.infrastructure.entity.ExecucaoEventoEntity;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

/**
 * Mapper entre o evento de domínio e a entidade JPA.
 */
@Mapper(componentModel = "cdi", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface ExecucaoEventoEntityMapper {

    /**
     * Converte o evento de domínio para entidade.
     *
     * @param evento evento de domínio
     * @return entidade JPA
     */
    ExecucaoEventoEntity toEntity(ExecucaoEvento evento);

    /**
     * Reconstrói o evento de domínio.
     *
     * @param entity entidade JPA
     * @return evento de domínio
     */
    default ExecucaoEvento toDomain(ExecucaoEventoEntity entity) {
        if (entity == null) {
            return null;
        }
        return ExecucaoEvento.reconstitute(
                entity.getId(),
                entity.getUuid(),
                entity.getExecucaoUuid(),
                entity.getOsUuid(),
                entity.getTipoEvento(),
                entity.getStatusAnterior(),
                entity.getStatusNovo(),
                entity.getFaseAnterior(),
                entity.getFaseNova(),
                entity.getOrigem(),
                entity.getObservacao(),
                entity.getPayload(),
                entity.getOcorridoEm());
    }
}
