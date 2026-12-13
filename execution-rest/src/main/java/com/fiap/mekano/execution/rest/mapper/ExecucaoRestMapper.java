package com.fiap.mekano.execution.rest.mapper;

import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.ExecucaoEvento;
import com.fiap.mekano.execution.domain.port.in.query.ItemFila;
import com.fiap.mekano.execution.domain.port.in.query.ResultadoFinalizacao;
import com.fiap.mekano.execution.rest.dto.ExecucaoResponse;
import com.fiap.mekano.execution.rest.dto.FilaItemResponse;
import com.fiap.mekano.execution.rest.dto.FinalizacaoResponse;
import com.fiap.mekano.execution.rest.dto.HistoricoItemResponse;
import com.fiap.mekano.execution.rest.dto.StatusExecucaoResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/**
 * Mapper entre o domínio e os DTOs de resposta.
 */
@Mapper(componentModel = "cdi", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface ExecucaoRestMapper {

    /**
     * Converte a execução para o detalhe da API.
     *
     * @param execucao aggregate
     * @return DTO de detalhe
     */
    @Mapping(target = "execucaoUuid", source = "uuid")
    @Mapping(target = "prioridade", source = "prioridade.valor")
    @Mapping(target = "atualizadoEm", expression = "java(execucao.atualizadoEm())")
    ExecucaoResponse toResponse(Execucao execucao);

    /**
     * Converte o item de fila para o DTO da API.
     *
     * @param item item da fila
     * @return DTO do item
     */
    @Mapping(target = "osUuid", source = "execucao.osUuid")
    @Mapping(target = "execucaoUuid", source = "execucao.uuid")
    @Mapping(target = "clienteUuid", source = "execucao.clienteUuid")
    @Mapping(target = "veiculoUuid", source = "execucao.veiculoUuid")
    @Mapping(target = "descricaoProblema", source = "execucao.descricaoProblema")
    @Mapping(target = "fase", source = "execucao.fase")
    @Mapping(target = "status", source = "execucao.status")
    @Mapping(target = "prioridade", source = "execucao.prioridade.valor")
    @Mapping(target = "posicao", source = "posicao")
    @Mapping(target = "tempoEsperaMinutos", source = "tempoEsperaMinutos")
    @Mapping(target = "mecanicoUuid", source = "execucao.mecanicoUuid")
    @Mapping(target = "entrouEm", source = "execucao.entrouEm")
    FilaItemResponse toFilaItem(ItemFila item);

    /**
     * Converte o evento de histórico para o DTO da API.
     *
     * @param evento evento de domínio
     * @return DTO do histórico
     */
    HistoricoItemResponse toHistoricoItem(ExecucaoEvento evento);

    /**
     * Converte a execução para o resumo público.
     *
     * @param execucao aggregate
     * @return DTO de status
     */
    @Mapping(target = "atualizadoEm", expression = "java(execucao.atualizadoEm())")
    StatusExecucaoResponse toStatus(Execucao execucao);

    /**
     * Converte o resultado da finalização assíncrona para a resposta da API.
     *
     * @param resultado resultado do comando
     * @return DTO de finalização
     */
    @Mapping(target = "osUuid", source = "execucao.osUuid")
    @Mapping(target = "execucaoUuid", source = "execucao.uuid")
    @Mapping(target = "status", source = "execucao.status")
    @Mapping(target = "finalizacaoSolicitadaEm", source = "execucao.finalizacaoSolicitadaEm")
    FinalizacaoResponse toFinalizacao(ResultadoFinalizacao resultado);
}
