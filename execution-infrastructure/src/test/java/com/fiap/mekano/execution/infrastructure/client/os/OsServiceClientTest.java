package com.fiap.mekano.execution.infrastructure.client.os;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.valueobject.ItemDiagnostico;
import com.fiap.mekano.execution.domain.valueobject.StatusOs;
import com.fiap.mekano.execution.domain.valueobject.TipoItemDiagnostico;
import com.fiap.mekano.execution.infrastructure.client.auth.ServiceTokenProvider;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OsServiceClientTest {

    private static final UUID OS = UUID.fromString("77777777-7777-7777-7777-777777777777");
    private static final UUID REFERENCIA = UUID.fromString("55555555-5555-5555-5555-555555555555");

    @Mock
    private OsServiceRestClient restClient;

    @Mock
    private ServiceTokenProvider tokenProvider;

    private OsServiceClient client;

    @BeforeEach
    void setUp() {
        client = new OsServiceClient(restClient, tokenProvider, true);
    }

    @Test
    void deveConsultarStatus() {
        when(restClient.consultarStatus(OS)).thenReturn(new OsStatusResponse(OS, "EM_DIAGNOSTICO"));

        StatusOs status = client.consultarStatus(OS);

        assertThat(status.osUuid()).isEqualTo(OS);
        assertThat(status.estaEm("EM_DIAGNOSTICO")).isTrue();
    }

    @Test
    void deveInvalidarTokenETentarUmaVezAoReceber401() {
        when(restClient.consultarStatus(OS)).thenThrow(erro(401))
                .thenReturn(new OsStatusResponse(OS, "EM_DIAGNOSTICO"));

        StatusOs status = client.consultarStatus(OS);

        assertThat(status.estaEm("EM_DIAGNOSTICO")).isTrue();
        verify(tokenProvider).invalidar();
        verify(restClient, org.mockito.Mockito.times(2)).consultarStatus(OS);
    }

    @Test
    void deveTraduzirQuando401PersistirAposNovaTentativa() {
        doThrow(erro(401)).when(restClient).iniciarDiagnostico(OS);

        assertThatThrownBy(() -> client.iniciarDiagnostico(OS))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(503);
        verify(tokenProvider).invalidar();
        verify(restClient, org.mockito.Mockito.times(2)).iniciarDiagnostico(OS);
    }

    @Test
    void deveTraduzir404() {
        when(restClient.consultarStatus(OS)).thenThrow(erro(404));

        assertThatThrownBy(() -> client.consultarStatus(OS))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(404);
    }

    @Test
    void deveTraduzir409E422LegadoParaConflito() {
        doThrow(erro(422)).when(restClient).iniciarDiagnostico(OS);

        assertThatThrownBy(() -> client.iniciarDiagnostico(OS))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(409);
    }

    @Test
    void deveTraduzir400() {
        doThrow(erro(400)).when(restClient).iniciarDiagnostico(OS);

        assertThatThrownBy(() -> client.iniciarDiagnostico(OS))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(400);
    }

    @Test
    void deveTraduzir503() {
        doThrow(erro(503)).when(restClient).iniciarDiagnostico(OS);

        assertThatThrownBy(() -> client.iniciarDiagnostico(OS))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(503);
    }

    @Test
    void deveEnviarDescricaoEItensAoFinalizar() {
        client.finalizarDiagnostico(OS, "Pastilhas gastas",
                List.of(new ItemDiagnostico(REFERENCIA, TipoItemDiagnostico.PECA, 4)));

        ArgumentCaptor<DiagnosticoOsRequest> request = ArgumentCaptor.forClass(DiagnosticoOsRequest.class);
        verify(restClient).finalizarDiagnostico(eq(OS), request.capture());
        assertThat(request.getValue().descricao()).isEqualTo("Pastilhas gastas");
        assertThat(request.getValue().itens())
                .containsExactly(new ItemDiagnosticoOsRequest(REFERENCIA, "PECA", 4));
    }

    @Test
    void deveEnviarMecanicoAoIniciarExecucao() {
        UUID mecanico = UUID.fromString("99999999-9999-9999-9999-999999999999");

        client.iniciarExecucao(OS, mecanico, "Início do reparo");

        ArgumentCaptor<IniciarExecucaoOsRequest> request = ArgumentCaptor.forClass(IniciarExecucaoOsRequest.class);
        verify(restClient).iniciarExecucao(eq(OS), request.capture());
        assertThat(request.getValue().mecanicoUuid()).isEqualTo(mecanico);
        assertThat(request.getValue().observacao()).isEqualTo("Início do reparo");
    }

    @Test
    void deveTraduzir409AoIniciarExecucao() {
        doThrow(erro(409)).when(restClient).iniciarExecucao(eq(OS), org.mockito.ArgumentMatchers.any());

        assertThatThrownBy(() -> client.iniciarExecucao(OS, UUID.randomUUID(), null))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(409);
    }

    @Test
    void deveFalharQuandoIntegracaoDesabilitada() {
        OsServiceClient desabilitado = new OsServiceClient(restClient, tokenProvider, false);

        assertThatThrownBy(() -> desabilitado.iniciarDiagnostico(OS))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(503);
        verifyNoInteractions(restClient);
    }

    private WebApplicationException erro(int status) {
        return new WebApplicationException(Response.status(status).build());
    }
}
