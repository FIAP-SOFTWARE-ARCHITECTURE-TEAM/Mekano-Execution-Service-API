package com.fiap.mekano.execution.infrastructure.mapper;

import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;
import com.fiap.mekano.execution.infrastructure.entity.ExecucaoEntity;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

/**
 * Mapper entre o aggregate {@link Execucao} e a entidade JPA.
 */
@Mapper(componentModel = "cdi", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface ExecucaoEntityMapper {

    /**
     * Converte a execução de domínio para entidade.
     *
     * @param execucao aggregate
     * @return entidade JPA
     */
    ExecucaoEntity toEntity(Execucao execucao);

    /**
     * Reconstrói o aggregate a partir da entidade.
     *
     * @param entity entidade JPA
     * @return aggregate de domínio
     */
    default Execucao toDomain(ExecucaoEntity entity) {
        if (entity == null) {
            return null;
        }
        return Execucao.reconstitute(
                entity.getId(),
                entity.getUuid(),
                entity.getOsUuid(),
                entity.getClienteUuid(),
                entity.getVeiculoUuid(),
                entity.getDescricaoProblema(),
                entity.getStatus(),
                entity.getFase(),
                entity.getStatusAnteriorPausa(),
                valorParaPrioridade(entity.getPrioridade()),
                entity.getMecanicoUuid(),
                entity.getMotivoPausa(),
                entity.getUltimaObservacao(),
                entity.getEntrouEm(),
                entity.getDiagnosticoIniciadoEm(),
                entity.getDiagnosticoFinalizadoEm(),
                entity.getReparoIniciadoEm(),
                entity.getFinalizacaoSolicitadaEm(),
                entity.getFinalizadaEm(),
                entity.getCanceladaEm(),
                entity.getMotivoCancelamento(),
                entity.getVersion());
    }

    /**
     * Converte a prioridade de domínio para o valor persistido.
     *
     * @param prioridade prioridade
     * @return valor inteiro
     */
    default Integer prioridadeParaValor(PrioridadeExecucao prioridade) {
        return prioridade == null ? null : prioridade.getValor();
    }

    /**
     * Converte o valor persistido para a prioridade de domínio.
     *
     * @param valor valor inteiro
     * @return prioridade de domínio
     */
    default PrioridadeExecucao valorParaPrioridade(Integer valor) {
        return valor == null ? PrioridadeExecucao.padrao() : PrioridadeExecucao.de(valor);
    }
}
