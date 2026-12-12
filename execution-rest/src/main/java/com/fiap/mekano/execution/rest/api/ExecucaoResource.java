package com.fiap.mekano.execution.rest.api;

import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.port.in.ExecucaoUseCase;
import com.fiap.mekano.execution.domain.port.in.command.FinalizarDiagnosticoCommand;
import com.fiap.mekano.execution.domain.port.in.command.IniciarDiagnosticoCommand;
import com.fiap.mekano.execution.domain.port.in.command.SimularAprovacaoCommand;
import com.fiap.mekano.execution.domain.port.in.query.FiltroExecucao;
import com.fiap.mekano.execution.domain.valueobject.ItemDiagnostico;
import com.fiap.mekano.execution.rest.dto.ExecucaoResponse;
import com.fiap.mekano.execution.rest.dto.FinalizarDiagnosticoRequest;
import com.fiap.mekano.execution.rest.dto.HistoricoItemResponse;
import com.fiap.mekano.execution.rest.dto.IniciarDiagnosticoRequest;
import com.fiap.mekano.execution.rest.dto.PaginaResponse;
import com.fiap.mekano.execution.rest.dto.SimularAprovacaoRequest;
import com.fiap.mekano.execution.rest.dto.StatusExecucaoResponse;
import com.fiap.mekano.execution.rest.mapper.ExecucaoRestMapper;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.util.List;
import java.util.UUID;

/**
 * Endpoints de leitura das execuções.
 *
 * <p>TODO Sprint 4: {@code @RolesAllowed({"mecanico", "admin"})} nos detalhes e
 * {@code @PermitAll} no resumo de status.</p>
 */
@Path("/execucoes")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@Tag(name = "Execuções", description = "Consulta das execuções e do histórico")
public class ExecucaoResource {

    private static final int TAMANHO_MAXIMO = 100;

    private final ExecucaoUseCase execucaoUseCase;
    private final ExecucaoRestMapper mapper;

    /**
     * Cria o resource.
     *
     * @param execucaoUseCase casos de uso de execução
     * @param mapper          mapper de respostas
     */
    @Inject
    public ExecucaoResource(ExecucaoUseCase execucaoUseCase, ExecucaoRestMapper mapper) {
        this.execucaoUseCase = execucaoUseCase;
        this.mapper = mapper;
    }

    /**
     * Lista execuções com filtros e paginação.
     *
     * @param status       filtro por status
     * @param fase         filtro por fase
     * @param mecanicoUuid filtro por mecânico
     * @param page         página (0-based)
     * @param size         tamanho da página
     * @return página de execuções
     */
    @GET
    @Operation(summary = "Lista execuções")
    public PaginaResponse<ExecucaoResponse> listar(@QueryParam("status") StatusExecucao status,
                                                   @QueryParam("fase") FaseExecucao fase,
                                                   @QueryParam("mecanicoUuid") UUID mecanicoUuid,
                                                   @QueryParam("page") Integer page,
                                                   @QueryParam("size") Integer size) {
        FiltroExecucao filtro = new FiltroExecucao(status, fase, mecanicoUuid,
                pagina(page), tamanho(size));
        return PaginaResponse.de(execucaoUseCase.listar(filtro), mapper::toResponse);
    }

    /**
     * Detalha a execução de uma OS.
     *
     * @param osUuid identificador da OS
     * @return detalhe da execução
     */
    @GET
    @Path("/{osUuid}")
    @Operation(summary = "Detalha a execução de uma OS")
    public ExecucaoResponse consultar(@PathParam("osUuid") UUID osUuid) {
        return mapper.toResponse(execucaoUseCase.consultar(osUuid));
    }

    /**
     * Lista o histórico de uma execução.
     *
     * @param osUuid identificador da OS
     * @param page   página (0-based)
     * @param size   tamanho da página
     * @return página de eventos
     */
    @GET
    @Path("/{osUuid}/historico")
    @Operation(summary = "Lista o histórico de uma execução")
    public PaginaResponse<HistoricoItemResponse> historico(@PathParam("osUuid") UUID osUuid,
                                                           @QueryParam("page") Integer page,
                                                           @QueryParam("size") Integer size) {
        return PaginaResponse.de(execucaoUseCase.historico(osUuid, pagina(page), tamanho(size)),
                mapper::toHistoricoItem);
    }

    /**
     * Resumo público do status operacional.
     *
     * @param osUuid identificador da OS
     * @return status resumido
     */
    @GET
    @Path("/{osUuid}/status")
    @Operation(summary = "Resumo do status operacional")
    public StatusExecucaoResponse status(@PathParam("osUuid") UUID osUuid) {
        return mapper.toStatus(execucaoUseCase.consultar(osUuid));
    }

    /**
     * Inicia o diagnóstico, solicitando a transição ao OS Service.
     *
     * @param osUuid  identificador da OS
     * @param request dados opcionais do início do diagnóstico
     * @return execução atualizada
     */
    @POST
    @Path("/{osUuid}/iniciar-diagnostico")
    @Operation(summary = "Inicia o diagnóstico de uma OS")
    public ExecucaoResponse iniciarDiagnostico(@PathParam("osUuid") UUID osUuid,
                                               @Valid IniciarDiagnosticoRequest request) {
        UUID mecanicoUuid = request == null ? null : request.getMecanicoUuid();
        String observacao = request == null ? null : request.getObservacao();
        return mapper.toResponse(execucaoUseCase.iniciarDiagnostico(
                new IniciarDiagnosticoCommand(osUuid, mecanicoUuid, observacao)));
    }

    /**
     * Finaliza o diagnóstico, solicitando a transição ao OS Service e registrando descrição e
     * itens no histórico local.
     *
     * @param osUuid  identificador da OS
     * @param request descrição, itens e observação opcional
     * @return execução atualizada
     */
    @POST
    @Path("/{osUuid}/finalizar-diagnostico")
    @Operation(summary = "Finaliza o diagnóstico de uma OS")
    public ExecucaoResponse finalizarDiagnostico(@PathParam("osUuid") UUID osUuid,
                                                 @Valid FinalizarDiagnosticoRequest request) {
        String descricao = request == null ? null : request.getDescricao();
        String observacao = request == null ? null : request.getObservacao();
        List<ItemDiagnostico> itens = request == null || request.getItens() == null
                ? List.of()
                : request.getItens().stream()
                .map(item -> new ItemDiagnostico(item.getReferenciaUuid(), item.getTipo(),
                        item.getQuantidade() == null ? 0 : item.getQuantidade()))
                .toList();
        return mapper.toResponse(execucaoUseCase.finalizarDiagnostico(
                new FinalizarDiagnosticoCommand(osUuid, descricao, itens, observacao)));
    }

    /**
     * Simula a aprovação do orçamento (dev/test), avançando para {@code AGUARDANDO_REPARO}.
     *
     * @param osUuid  identificador da OS
     * @param request observação opcional
     * @return execução atualizada
     */
    @POST
    @Path("/{osUuid}/simular-aprovacao")
    @Operation(summary = "Simula a aprovação do orçamento (dev/test)")
    public ExecucaoResponse simularAprovacao(@PathParam("osUuid") UUID osUuid,
                                             @Valid SimularAprovacaoRequest request) {
        String observacao = request == null ? null : request.getObservacao();
        return mapper.toResponse(execucaoUseCase.simularAprovacao(
                new SimularAprovacaoCommand(osUuid, observacao)));
    }

    private int pagina(Integer page) {
        return page == null || page < 0 ? 0 : page;
    }

    private int tamanho(Integer size) {
        if (size == null || size < 1) {
            return 20;
        }
        return Math.min(size, TAMANHO_MAXIMO);
    }
}
