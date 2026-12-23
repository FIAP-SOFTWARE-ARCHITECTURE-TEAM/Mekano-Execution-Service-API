package com.fiap.mekano.execution.infrastructure.dynamo;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.ExecucaoEvento;
import com.fiap.mekano.execution.domain.model.OutboxEvent;
import com.fiap.mekano.execution.domain.port.out.MudancaExecucao;
import com.fiap.mekano.execution.domain.port.out.PersistenciaTransacionalPort;
import com.fiap.mekano.execution.domain.valueobject.Instantes;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Gravação atômica do Execution em uma única {@code TransactWriteItems} (RN-051):
 * execução com bloqueio otimista por {@code VERSION} ({@code ConditionExpression}), histórico
 * append-only ({@code attribute_not_exists}), outbox e {@code processed_events}.
 */
@ApplicationScoped
public class DynamoPersistenciaAdapter implements PersistenciaTransacionalPort {

    private static final String CONDICAO_CONDICIONAL = "ConditionalCheckFailed";

    private final DynamoDbClient client;
    private final TabelasDynamo tabelas;
    private final long retencaoProcessadosDias;

    /**
     * Cria o adapter.
     *
     * @param client                  cliente DynamoDB
     * @param tabelas                 nomes das tabelas
     * @param retencaoProcessadosDias retenção, em dias, da marca de idempotência (TTL)
     */
    @Inject
    public DynamoPersistenciaAdapter(DynamoDbClient client,
                                     TabelasDynamo tabelas,
                                     @ConfigProperty(name = "mekano.dynamodb.processed-retencao-dias",
                                             defaultValue = "30") long retencaoProcessadosDias) {
        this.client = client;
        this.tabelas = tabelas;
        this.retencaoProcessadosDias = Math.max(1, retencaoProcessadosDias);
    }

    @Override
    public void gravar(MudancaExecucao mudanca) {
        List<TransactWriteItem> itens = new ArrayList<>();
        Execucao execucao = mudanca.execucao();
        boolean nova = execucao != null && execucao.getVersion() == null;
        long novaVersao = 0;

        if (execucao != null) {
            novaVersao = nova ? 0 : execucao.getVersion() + 1;
            itens.add(itemDaExecucao(execucao, nova, novaVersao, mudanca));
        }
        int indice = 0;
        for (ExecucaoEvento evento : mudanca.eventos()) {
            itens.add(put(tabelas.execucaoEventos(), ItemMapper.paraItem(evento, novaVersao, indice++),
                    "attribute_not_exists(" + Attr.OS_UUID + ")", Map.of(), Map.of()));
        }
        for (OutboxEvent saida : mudanca.outbox()) {
            itens.add(put(tabelas.outboxEvents(), ItemMapper.paraItem(saida),
                    "attribute_not_exists(" + Attr.EVENT_ID + ")", Map.of(), Map.of()));
        }
        int inicioReenfileirar = itens.size();
        for (UUID eventId : mudanca.reenfileirar()) {
            itens.add(TransactWriteItem.builder()
                    .update(DynamoOutboxRepository.atualizacaoReenfileirar(tabelas.outboxEvents(), eventId))
                    .build());
        }
        int fimReenfileirar = itens.size();
        if (mudanca.processado() != null) {
            itens.add(itemProcessado(mudanca));
        }
        if (itens.isEmpty()) {
            return;
        }

        try {
            client.transactWriteItems(TransactWriteItemsRequest.builder().transactItems(itens).build());
        } catch (TransactionCanceledException ex) {
            throw traduzir(ex, execucao, nova, inicioReenfileirar, fimReenfileirar);
        }
        if (execucao != null) {
            execucao.atualizarVersaoPersistida(novaVersao);
        }
    }

    private TransactWriteItem itemDaExecucao(Execucao execucao, boolean nova, long novaVersao, MudancaExecucao m) {
        Map<String, AttributeValue> item = ItemMapper.paraItem(execucao, novaVersao, m.agora());
        if (nova) {
            return put(tabelas.execucoes(), item, "attribute_not_exists(" + Attr.OS_UUID + ")",
                    Map.of(), Map.of());
        }
        return put(tabelas.execucoes(), item, "#v = :versaoAtual", Map.of("#v", Attr.VERSION),
                Map.of(":versaoAtual", Attr.n(execucao.getVersion())));
    }

    private TransactWriteItem itemProcessado(MudancaExecucao m) {
        Map<String, AttributeValue> item = new HashMap<>();
        item.put(Attr.EVENTO_ID, Attr.s(m.processado().eventoId().toString()));
        Attr.putS(item, Attr.TIPO_EVENTO, m.processado().tipo());
        Attr.putS(item, Attr.PROCESSADO_EM, Instantes.formatar(m.agora()));
        item.put(Attr.TTL, Attr.n(m.agora().plusDays(retencaoProcessadosDias).toEpochSecond(ZoneOffset.UTC)));
        return put(tabelas.processedEvents(), item, "attribute_not_exists(" + Attr.EVENTO_ID + ")",
                Map.of(), Map.of());
    }

    private TransactWriteItem put(String tabela,
                                  Map<String, AttributeValue> item,
                                  String condicao,
                                  Map<String, String> nomes,
                                  Map<String, AttributeValue> valores) {
        Put.Builder put = Put.builder().tableName(tabela).item(item).conditionExpression(condicao);
        if (!nomes.isEmpty()) {
            put.expressionAttributeNames(nomes);
        }
        if (!valores.isEmpty()) {
            put.expressionAttributeValues(valores);
        }
        return TransactWriteItem.builder().put(put.build()).build();
    }

    private AppException traduzir(TransactionCanceledException ex, Execucao execucao, boolean nova,
                                  int inicioReenfileirar, int fimReenfileirar) {
        List<CancellationReason> motivos = ex.cancellationReasons();
        boolean temExecucao = execucao != null;
        for (int i = 0; i < motivos.size(); i++) {
            if (!CONDICAO_CONDICIONAL.equals(motivos.get(i).code())) {
                continue;
            }
            if (i >= inicioReenfileirar && i < fimReenfileirar) {
                return AppException.naoEncontrado("Evento a reenfileirar não existe no outbox");
            }
            if (temExecucao && i == 0) {
                return nova
                        ? AppException.conflito("A execução da OS %s já existe".formatted(execucao.getOsUuid()))
                        : AppException.concorrencia("A execução da OS %s foi alterada por outra operação; tente novamente"
                                .formatted(execucao.getOsUuid()));
            }
            return AppException.conflito("Gravação recusada: item já existente (evento já processado ou duplicado)");
        }
        return AppException.concorrencia("Gravação cancelada por conflito de transação; tente novamente");
    }
}
