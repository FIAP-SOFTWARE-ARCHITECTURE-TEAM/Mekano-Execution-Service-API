package com.fiap.mekano.execution.rest.api;

import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.port.in.ExecucaoUseCase;
import com.fiap.mekano.execution.domain.port.in.query.FiltroExecucao;
import com.fiap.mekano.execution.rest.dto.ExecucaoResponse;
import com.fiap.mekano.execution.rest.dto.HistoricoItemResponse;
import com.fiap.mekano.execution.rest.dto.PaginaResponse;
import com.fiap.mekano.execution.rest.dto.StatusExecucaoResponse;
import com.fiap.mekano.execution.rest.mapper.ExecucaoRestMapper;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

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
