package com.fiap.mekano.execution.rest.api;

import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.port.in.ExecucaoUseCase;
import com.fiap.mekano.execution.domain.port.in.FilaUseCase;
import com.fiap.mekano.execution.domain.port.in.command.AdmitirExecucaoCommand;
import com.fiap.mekano.execution.domain.port.in.command.AlterarPrioridadeCommand;
import com.fiap.mekano.execution.domain.port.in.command.AtribuirMecanicoCommand;
import com.fiap.mekano.execution.domain.port.in.query.FiltroFila;
import com.fiap.mekano.execution.domain.port.in.query.ResultadoAdmissao;
import com.fiap.mekano.execution.rest.dto.AdmitirExecucaoRequest;
import com.fiap.mekano.execution.rest.dto.AlterarPrioridadeRequest;
import com.fiap.mekano.execution.rest.dto.AtribuirMecanicoRequest;
import com.fiap.mekano.execution.rest.dto.FilaItemResponse;
import com.fiap.mekano.execution.rest.dto.PaginaResponse;
import com.fiap.mekano.execution.rest.mapper.ExecucaoRestMapper;
import com.fiap.mekano.execution.rest.security.Perfis;
import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.util.UUID;

/**
 * Endpoints da fila de execução.
 *
 * <p>Perfis conforme a matriz de SECURITY.md §2.2 (RN-046); escrita também para {@code service:os}.</p>
 */
@Path("/fila")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@Tag(name = "Fila", description = "Fila de execução e prioridade das OS")
public class FilaResource {

    private static final int TAMANHO_MAXIMO = 100;

    private final FilaUseCase filaUseCase;
    private final ExecucaoUseCase execucaoUseCase;
    private final ExecucaoRestMapper mapper;

    /**
     * Cria o resource.
     *
     * @param filaUseCase     casos de uso da fila
     * @param execucaoUseCase casos de uso de execução
     * @param mapper          mapper de respostas
     */
    @Inject
    public FilaResource(FilaUseCase filaUseCase,
                        ExecucaoUseCase execucaoUseCase,
                        ExecucaoRestMapper mapper) {
        this.filaUseCase = filaUseCase;
        this.execucaoUseCase = execucaoUseCase;
        this.mapper = mapper;
    }

    /**
     * Lista a fila ordenada por prioridade e entrada.
     *
     * @param fase         filtro por fase
     * @param status       filtro por status
     * @param mecanicoUuid filtro por mecânico
     * @param prioridade   filtro por prioridade
     * @param page         página (0-based)
     * @param size         tamanho da página
     * @return página de itens da fila
     */
    @GET
    @RolesAllowed({Perfis.RECEPCIONISTA, Perfis.MECANICO, Perfis.ADMINISTRADOR})
    @Operation(summary = "Lista a fila de execução")
    public PaginaResponse<FilaItemResponse> listar(@QueryParam("fase") FaseExecucao fase,
                                                   @QueryParam("status") StatusExecucao status,
                                                   @QueryParam("mecanicoUuid") UUID mecanicoUuid,
                                                   @QueryParam("prioridade") Integer prioridade,
                                                   @QueryParam("page") Integer page,
                                                   @QueryParam("size") Integer size) {
        FiltroFila filtro = new FiltroFila(fase, status, mecanicoUuid, prioridade,
                pagina(page), tamanho(size));
        return PaginaResponse.de(filaUseCase.listar(filtro), mapper::toFilaItem);
    }

    /**
     * Consulta um item da fila.
     *
     * @param osUuid identificador da OS
     * @return item com posição e tempo de espera
     */
    @GET
    @Path("/{osUuid}")
    @RolesAllowed({Perfis.RECEPCIONISTA, Perfis.MECANICO, Perfis.ADMINISTRADOR})
    @Operation(summary = "Consulta um item da fila")
    public FilaItemResponse consultar(@PathParam("osUuid") UUID osUuid) {
        return mapper.toFilaItem(filaUseCase.consultar(osUuid));
    }

    /**
     * Admite uma OS na fila (idempotente por {@code osUuid}).
     *
     * @param request dados da admissão
     * @return {@code 201} quando criada, {@code 200} quando já existia
     */
    @POST
    @RolesAllowed({Perfis.RECEPCIONISTA, Perfis.ADMINISTRADOR, Perfis.SERVICO_OS})
    @Operation(summary = "Admite uma OS na fila")
    public Response admitir(@Valid AdmitirExecucaoRequest request) {
        ResultadoAdmissao resultado = execucaoUseCase.admitir(new AdmitirExecucaoCommand(
                request.getOsUuid(), request.getClienteUuid(), request.getVeiculoUuid(),
                request.getDescricaoProblema(), request.getPrioridade(), request.getObservacao()));

        FilaItemResponse body = mapper.toFilaItem(filaUseCase.consultar(resultado.execucao().getOsUuid()));
        return Response.status(resultado.criada() ? Response.Status.CREATED : Response.Status.OK)
                .entity(body)
                .build();
    }

    /**
     * Altera a prioridade de um item da fila.
     *
     * @param osUuid  identificador da OS
     * @param request nova prioridade
     * @return item atualizado
     */
    @PATCH
    @Path("/{osUuid}/prioridade")
    @RolesAllowed({Perfis.RECEPCIONISTA, Perfis.ADMINISTRADOR, Perfis.SERVICO_OS})
    @Operation(summary = "Altera a prioridade de um item da fila")
    public FilaItemResponse alterarPrioridade(@PathParam("osUuid") UUID osUuid,
                                              @Valid AlterarPrioridadeRequest request) {
        execucaoUseCase.alterarPrioridade(new AlterarPrioridadeCommand(
                osUuid, request.getPrioridade(), request.getObservacao()));
        return mapper.toFilaItem(filaUseCase.consultar(osUuid));
    }

    /**
     * Atribui um mecânico a um item da fila.
     *
     * @param osUuid  identificador da OS
     * @param request mecânico a atribuir
     * @return item atualizado
     */
    @PATCH
    @Path("/{osUuid}/mecanico")
    @RolesAllowed({Perfis.RECEPCIONISTA, Perfis.ADMINISTRADOR, Perfis.SERVICO_OS})
    @Operation(summary = "Atribui um mecânico a um item da fila")
    public FilaItemResponse atribuirMecanico(@PathParam("osUuid") UUID osUuid,
                                             @Valid AtribuirMecanicoRequest request) {
        execucaoUseCase.atribuirMecanico(new AtribuirMecanicoCommand(
                osUuid, request.getMecanicoUuid(), request.getObservacao()));
        return mapper.toFilaItem(filaUseCase.consultar(osUuid));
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
