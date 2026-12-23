package com.fiap.mekano.execution.infrastructure.dynamo;

import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.FilaStatus;
import com.fiap.mekano.execution.domain.model.Pagina;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.port.in.query.FiltroExecucao;
import com.fiap.mekano.execution.domain.port.in.query.FiltroFila;
import com.fiap.mekano.execution.domain.port.out.ExecucaoRepositoryPort;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Leitura das execuções no DynamoDB.
 *
 * <p>A fila (RN-013) lê as 5 partições do índice esparso {@code gsi_fila} na ordem fixa, cada uma
 * por {@code FILA_ORDEM} crescente (prioridade 9 primeiro e, dentro dela, a mais antiga).</p>
 */
@ApplicationScoped
public class DynamoExecucaoRepository implements ExecucaoRepositoryPort {

    private final DynamoDbClient client;
    private final TabelasDynamo tabelas;

    /**
     * Cria o repositório.
     *
     * @param client  cliente DynamoDB
     * @param tabelas nomes das tabelas
     */
    @Inject
    public DynamoExecucaoRepository(DynamoDbClient client, TabelasDynamo tabelas) {
        this.client = client;
        this.tabelas = tabelas;
    }

    @Override
    public Optional<Execucao> buscarPorOsUuid(UUID osUuid) {
        Map<String, AttributeValue> item = client.getItem(GetItemRequest.builder()
                        .tableName(tabelas.execucoes())
                        .key(Map.of(Attr.OS_UUID, Attr.s(osUuid.toString())))
                        .consistentRead(true)
                        .build())
                .item();
        return item == null || item.isEmpty() ? Optional.empty() : Optional.of(ItemMapper.paraExecucao(item));
    }

    @Override
    public Pagina<Execucao> listar(FiltroExecucao filtro) {
        FiltroExecucao aplicado = filtro == null ? new FiltroExecucao(null, null, null, 0, 20) : filtro;

        List<Map<String, AttributeValue>> itens;
        if (aplicado.status() != null) {
            itens = consultarIndice(TabelasDynamo.GSI_STATUS, "#pk = :pk", Map.of("#pk", Attr.STATUS),
                    aplicado.status().name());
        } else if (aplicado.mecanicoUuid() != null) {
            itens = consultarIndice(TabelasDynamo.GSI_MECANICO, "#pk = :pk",
                    Map.of("#pk", Attr.MECANICO_UUID), aplicado.mecanicoUuid().toString());
        } else {
            itens = varrerTabela();
        }

        List<Execucao> todas = itens.stream()
                .map(ItemMapper::paraExecucao)
                .filter(e -> aplicado.status() == null || e.getStatus() == aplicado.status())
                .filter(e -> aplicado.fase() == null || e.getFase() == aplicado.fase())
                .filter(e -> aplicado.mecanicoUuid() == null || aplicado.mecanicoUuid().equals(e.getMecanicoUuid()))
                .sorted(Comparator.comparing(Execucao::getEntrouEm, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(e -> e.getOsUuid().toString()))
                .toList();

        int inicio = (int) Math.min((long) aplicado.page() * aplicado.size(), todas.size());
        int fim = (int) Math.min((long) inicio + aplicado.size(), todas.size());
        return new Pagina<>(todas.subList(inicio, fim), aplicado.page(), aplicado.size(), todas.size());
    }

    @Override
    public List<Execucao> listarFila(FiltroFila filtro) {
        List<FilaStatus> particoes = FilaStatus.ordemDaFila();
        List<Execucao> fila = new ArrayList<>();
        for (FilaStatus particao : particoes) {
            fila.addAll(lerParticaoDaFila(particao, filtro));
        }
        return fila;
    }

    @Override
    public List<Execucao> listarPorStatuses(List<StatusExecucao> statuses, int limite) {
        if (statuses == null || statuses.isEmpty()) {
            return List.of();
        }
        List<Execucao> encontradas = new ArrayList<>();
        for (StatusExecucao status : statuses) {
            consultarIndice(TabelasDynamo.GSI_STATUS, "#pk = :pk", Map.of("#pk", Attr.STATUS), status.name())
                    .stream().map(ItemMapper::paraExecucao).forEach(encontradas::add);
        }
        return encontradas.stream()
                .sorted(Comparator.comparing(Execucao::getEntrouEm, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(e -> e.getOsUuid().toString()))
                .limit(Math.max(1, limite))
                .toList();
    }

    private List<Execucao> lerParticaoDaFila(FilaStatus particao, FiltroFila filtro) {
        FiltroFila aplicado = filtro == null ? new FiltroFila(null, null, null, null, 0, Integer.MAX_VALUE) : filtro;

        StringBuilder condicao = new StringBuilder("#pk = :pk");
        Map<String, String> nomes = new java.util.HashMap<>(Map.of("#pk", Attr.FILA_STATUS));
        Map<String, AttributeValue> valores = new java.util.HashMap<>();
        valores.put(":pk", Attr.s(particao.name()));
        if (aplicado.prioridade() != null) {
            // FILA_ORDEM começa pelo dígito 9 - prioridade: o filtro de prioridade é uma condição de chave.
            int ordem = PrioridadeExecucao.de(aplicado.prioridade()).ordemDaFila();
            condicao.append(" AND begins_with(#sk, :prefixo)");
            nomes.put("#sk", Attr.FILA_ORDEM);
            valores.put(":prefixo", Attr.s(ordem + "#"));
        }

        List<Execucao> lidas = new ArrayList<>();
        Map<String, AttributeValue> inicio = null;
        do {
            var resposta = client.query(QueryRequest.builder()
                    .tableName(tabelas.execucoes())
                    .indexName(TabelasDynamo.GSI_FILA)
                    .keyConditionExpression(condicao.toString())
                    .expressionAttributeNames(nomes)
                    .expressionAttributeValues(valores)
                    .scanIndexForward(true)
                    .exclusiveStartKey(inicio)
                    .build());
            resposta.items().stream().map(ItemMapper::paraExecucao).forEach(lidas::add);
            inicio = resposta.hasLastEvaluatedKey() ? resposta.lastEvaluatedKey() : null;
        } while (inicio != null);

        return lidas.stream()
                .filter(e -> aplicado.fase() == null || e.getFase() == aplicado.fase())
                .filter(e -> aplicado.status() == null || e.getStatus() == aplicado.status())
                .filter(e -> aplicado.mecanicoUuid() == null || aplicado.mecanicoUuid().equals(e.getMecanicoUuid()))
                .toList();
    }

    private List<Map<String, AttributeValue>> consultarIndice(String indice,
                                                              String condicao,
                                                              Map<String, String> nomes,
                                                              String valorChave) {
        List<Map<String, AttributeValue>> itens = new ArrayList<>();
        Map<String, AttributeValue> inicio = null;
        do {
            var resposta = client.query(QueryRequest.builder()
                    .tableName(tabelas.execucoes())
                    .indexName(indice)
                    .keyConditionExpression(condicao)
                    .expressionAttributeNames(nomes)
                    .expressionAttributeValues(Map.of(":pk", Attr.s(valorChave)))
                    .exclusiveStartKey(inicio)
                    .build());
            itens.addAll(resposta.items());
            inicio = resposta.hasLastEvaluatedKey() ? resposta.lastEvaluatedKey() : null;
        } while (inicio != null);
        return itens;
    }

    private List<Map<String, AttributeValue>> varrerTabela() {
        List<Map<String, AttributeValue>> itens = new ArrayList<>();
        Map<String, AttributeValue> inicio = null;
        do {
            var resposta = client.scan(ScanRequest.builder()
                    .tableName(tabelas.execucoes())
                    .exclusiveStartKey(inicio)
                    .build());
            itens.addAll(resposta.items());
            inicio = resposta.hasLastEvaluatedKey() ? resposta.lastEvaluatedKey() : null;
        } while (inicio != null);
        return itens;
    }
}
