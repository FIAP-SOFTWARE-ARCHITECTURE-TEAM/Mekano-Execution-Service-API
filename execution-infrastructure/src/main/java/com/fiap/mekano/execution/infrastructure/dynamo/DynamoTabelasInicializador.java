package com.fiap.mekano.execution.infrastructure.dynamo;

import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

/**
 * Cria as tabelas no início da aplicação quando {@code mekano.dynamodb.criar-tabelas=true}
 * (desenvolvimento local e testes). Em produção as tabelas são provisionadas por Terraform
 * (RN-050), por isso o padrão é {@code false}.
 */
@ApplicationScoped
public class DynamoTabelasInicializador {

    private static final Logger LOG = Logger.getLogger(DynamoTabelasInicializador.class);

    private final DynamoDbClient client;
    private final TabelasDynamo tabelas;

    @ConfigProperty(name = "mekano.dynamodb.criar-tabelas", defaultValue = "false")
    boolean criarTabelas;

    /**
     * Cria o inicializador.
     *
     * @param client  cliente DynamoDB
     * @param tabelas nomes das tabelas
     */
    @Inject
    public DynamoTabelasInicializador(DynamoDbClient client, TabelasDynamo tabelas) {
        this.client = client;
        this.tabelas = tabelas;
    }

    void aoIniciar(@Observes StartupEvent evento) {
        if (!criarTabelas) {
            return;
        }
        LOG.info("Criando tabelas DynamoDB do Execution (mekano.dynamodb.criar-tabelas=true)");
        DynamoEsquema.criarTabelasSeAusentes(client, tabelas);
    }
}
