package com.fiap.mekano.execution.rest.api;

import jakarta.ws.rs.core.Application;
import org.eclipse.microprofile.openapi.annotations.OpenAPIDefinition;
import org.eclipse.microprofile.openapi.annotations.info.Info;

/**
 * Configuracao JAX-RS + OpenAPI do Mekano Execution.
 */
@OpenAPIDefinition(
        info = @Info(
                title = "Mekano Execution Service API",
                version = "1.0.0",
                description = """
                        Servico de execucao e producao do Mekano.
                        Gerencia a fila de execucao da OS, atualiza o status durante
                        diagnostico e reparos e comunica a finalizacao ao OS Service.
                        """
        )
)
public class ExecutionApplication extends Application {
}
