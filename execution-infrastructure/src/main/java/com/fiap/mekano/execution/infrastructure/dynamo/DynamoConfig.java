package com.fiap.mekano.execution.infrastructure.dynamo;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Produz a configuração dos nomes das tabelas DynamoDB.
 */
@ApplicationScoped
public class DynamoConfig {

    @ConfigProperty(name = "mekano.dynamodb.table-prefix")
    java.util.Optional<String> prefixo;

    /**
     * Nomes das tabelas do Execution.
     *
     * @return nomes físicos (prefixo opcional)
     */
    @Produces
    @Singleton
    public TabelasDynamo tabelasDynamo() {
        return new TabelasDynamo(prefixo.orElse(""));
    }
}
