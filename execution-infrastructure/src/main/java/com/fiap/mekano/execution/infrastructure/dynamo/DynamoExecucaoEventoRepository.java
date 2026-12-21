package com.fiap.mekano.execution.infrastructure.dynamo;

import com.fiap.mekano.execution.domain.model.ExecucaoEvento;
import com.fiap.mekano.execution.domain.model.Pagina;
import com.fiap.mekano.execution.domain.port.out.ExecucaoEventoRepositoryPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Leitura do histórico imutável ({@code execucao_eventos}): PK {@code OS_UUID}, SK
 * {@code OCORRIDO_EM_SEQ}, do mais recente para o mais antigo.
 */
@ApplicationScoped
public class DynamoExecucaoEventoRepository implements ExecucaoEventoRepositoryPort {

    private final DynamoDbClient client;
    private final TabelasDynamo tabelas;

    /**
     * Cria o repositório.
     *
     * @param client  cliente DynamoDB
     * @param tabelas nomes das tabelas
     */
    @Inject
    public DynamoExecucaoEventoRepository(DynamoDbClient client, TabelasDynamo tabelas) {
        this.client = client;
        this.tabelas = tabelas;
    }

    @Override
    public Pagina<ExecucaoEvento> listarPorOsUuid(UUID osUuid, int page, int size) {
        List<ExecucaoEvento> todos = new ArrayList<>();
        Map<String, AttributeValue> inicio = null;
        do {
            var resposta = client.query(QueryRequest.builder()
                    .tableName(tabelas.execucaoEventos())
                    .keyConditionExpression("#pk = :pk")
                    .expressionAttributeNames(Map.of("#pk", Attr.OS_UUID))
                    .expressionAttributeValues(Map.of(":pk", Attr.s(osUuid.toString())))
                    .scanIndexForward(false)
                    .consistentRead(true)
                    .exclusiveStartKey(inicio)
                    .build());
            resposta.items().stream().map(ItemMapper::paraEvento).forEach(todos::add);
            inicio = resposta.hasLastEvaluatedKey() ? resposta.lastEvaluatedKey() : null;
        } while (inicio != null);

        int pagina = Math.max(page, 0);
        int tamanho = Math.max(size, 0);
        int de = (int) Math.min((long) pagina * tamanho, todos.size());
        int ate = (int) Math.min((long) de + tamanho, todos.size());
        return new Pagina<>(todos.subList(de, ate), pagina, tamanho, todos.size());
    }
}
