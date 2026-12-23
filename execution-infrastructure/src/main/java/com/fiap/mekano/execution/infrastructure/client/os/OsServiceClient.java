package com.fiap.mekano.execution.infrastructure.client.os;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.exception.Messages;
import com.fiap.mekano.execution.domain.port.out.OsClientPort;
import com.fiap.mekano.execution.domain.valueobject.ItemDiagnostico;
import com.fiap.mekano.execution.domain.valueobject.StatusOs;
import com.fiap.mekano.execution.infrastructure.client.auth.ServiceTokenProvider;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.faulttolerance.CircuitBreaker;
import org.eclipse.microprofile.faulttolerance.Fallback;
import org.eclipse.microprofile.faulttolerance.Retry;
import org.eclipse.microprofile.faulttolerance.Timeout;
import org.eclipse.microprofile.faulttolerance.exceptions.FaultToleranceException;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Adaptador da porta {@link OsClientPort} sobre o cliente REST do OS Service.
 *
 * <p>Traduz falhas HTTP do OS para {@link AppException}: {@code 404} → {@code 404},
 * {@code 409} (e o antigo {@code 422}) → {@code 409} (reconciliado pelo serviço de aplicação) e indisponibilidade ou
 * timeout → {@code 503}, sem alterar o estado local.</p>
 */
@ApplicationScoped
public class OsServiceClient implements OsClientPort {

    private final OsServiceRestClient restClient;
    private final ServiceTokenProvider tokenProvider;
    private final boolean habilitado;

    /**
     * Cria o adaptador.
     *
     * @param restClient cliente REST do OS
     * @param tokenProvider provedor do token de serviço (invalidado ao receber {@code 401})
     * @param habilitado flag de integração habilitada
     */
    @Inject
    public OsServiceClient(@RestClient OsServiceRestClient restClient,
                           ServiceTokenProvider tokenProvider,
                           @ConfigProperty(name = "mekano.integration.os-service.enabled",
                                   defaultValue = "true") boolean habilitado) {
        this.restClient = restClient;
        this.tokenProvider = tokenProvider;
        this.habilitado = habilitado;
    }

    @Override
    @Timeout(value = 3, unit = ChronoUnit.SECONDS)
    @Retry(retryOn = ProcessingException.class, maxRetries = 2, delay = 200)
    @CircuitBreaker(requestVolumeThreshold = 4, failureRatio = 0.75, delay = 5000,
            skipOn = AppException.class)
    @Fallback(fallbackMethod = "statusIndisponivel",
            applyOn = {FaultToleranceException.class, ProcessingException.class})
    public StatusOs consultarStatus(UUID osUuid) {
        exigirHabilitado();
        try {
            OsStatusResponse resposta = comReautenticacao(() -> restClient.consultarStatus(osUuid));
            return new StatusOs(osUuid, resposta == null ? null : resposta.status());
        } catch (WebApplicationException ex) {
            throw traduzir(ex, osUuid);
        }
    }

    @Override
    @Timeout(value = 3, unit = ChronoUnit.SECONDS)
    @Retry(retryOn = ProcessingException.class, maxRetries = 2, delay = 200)
    @CircuitBreaker(requestVolumeThreshold = 4, failureRatio = 0.75, delay = 5000,
            skipOn = AppException.class)
    @Fallback(fallbackMethod = "inicioIndisponivel",
            applyOn = {FaultToleranceException.class, ProcessingException.class})
    public void iniciarDiagnostico(UUID osUuid) {
        exigirHabilitado();
        try {
            comReautenticacao(() -> {
                restClient.iniciarDiagnostico(osUuid);
                return null;
            });
        } catch (WebApplicationException ex) {
            throw traduzir(ex, osUuid);
        }
    }

    @Override
    @Timeout(value = 3, unit = ChronoUnit.SECONDS)
    @Retry(retryOn = ProcessingException.class, maxRetries = 2, delay = 200)
    @CircuitBreaker(requestVolumeThreshold = 4, failureRatio = 0.75, delay = 5000,
            skipOn = AppException.class)
    @Fallback(fallbackMethod = "finalizacaoIndisponivel",
            applyOn = {FaultToleranceException.class, ProcessingException.class})
    public void finalizarDiagnostico(UUID osUuid, String descricao, List<ItemDiagnostico> itens) {
        exigirHabilitado();
        try {
            List<ItemDiagnosticoOsRequest> itensOs = itens == null
                    ? List.of()
                    : itens.stream()
                    .map(item -> new ItemDiagnosticoOsRequest(
                            item.referenciaUuid(), item.tipo().name(), item.quantidade()))
                    .toList();
            comReautenticacao(() -> {
                restClient.finalizarDiagnostico(osUuid, new DiagnosticoOsRequest(descricao, itensOs));
                return null;
            });
        } catch (WebApplicationException ex) {
            throw traduzir(ex, osUuid);
        }
    }

    @Override
    @Timeout(value = 3, unit = ChronoUnit.SECONDS)
    @Retry(retryOn = ProcessingException.class, maxRetries = 2, delay = 200)
    @CircuitBreaker(requestVolumeThreshold = 4, failureRatio = 0.75, delay = 5000,
            skipOn = AppException.class)
    @Fallback(fallbackMethod = "execucaoIndisponivel",
            applyOn = {FaultToleranceException.class, ProcessingException.class})
    public void iniciarExecucao(UUID osUuid, UUID mecanicoUuid, String observacao) {
        exigirHabilitado();
        try {
            comReautenticacao(() -> {
                restClient.iniciarExecucao(osUuid, new IniciarExecucaoOsRequest(mecanicoUuid, observacao));
                return null;
            });
        } catch (WebApplicationException ex) {
            throw traduzir(ex, osUuid);
        }
    }

    /**
     * Executa a chamada e, ao receber {@code 401} (token de serviço expirado ou revogado), descarta o
     * token em cache e tenta uma única vez de novo com um token novo.
     */
    private <T> T comReautenticacao(Supplier<T> chamada) {
        try {
            return chamada.get();
        } catch (WebApplicationException ex) {
            if (ex.getResponse() == null || ex.getResponse().getStatus() != 401) {
                throw ex;
            }
            tokenProvider.invalidar();
            return chamada.get();
        }
    }

    private void exigirHabilitado() {
        if (!habilitado) {
            throw AppException.indisponivel(Messages.integracaoOsDesabilitada());
        }
    }

    private AppException traduzir(WebApplicationException ex, UUID osUuid) {
        int status = ex.getResponse() == null ? 503 : ex.getResponse().getStatus();
        return switch (status) {
            case 400 -> AppException.requisicaoInvalida(Messages.osRecusouRequisicao(osUuid));
            case 404 -> AppException.naoEncontrado(Messages.osNaoEncontrada(osUuid));
            case 409, 422 -> AppException.transicaoInvalida(Messages.transicaoOsRecusada(osUuid));
            default -> AppException.indisponivel(Messages.osIndisponivel(osUuid));
        };
    }

    private StatusOs statusIndisponivel(UUID osUuid) {
        throw AppException.indisponivel(Messages.osIndisponivel(osUuid));
    }

    private void inicioIndisponivel(UUID osUuid) {
        throw AppException.indisponivel(Messages.osIndisponivel(osUuid));
    }

    private void finalizacaoIndisponivel(UUID osUuid, String descricao, List<ItemDiagnostico> itens) {
        throw AppException.indisponivel(Messages.osIndisponivel(osUuid));
    }

    private void execucaoIndisponivel(UUID osUuid, UUID mecanicoUuid, String observacao) {
        throw AppException.indisponivel(Messages.osIndisponivel(osUuid));
    }
}
