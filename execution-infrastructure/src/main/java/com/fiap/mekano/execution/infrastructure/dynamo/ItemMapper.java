package com.fiap.mekano.execution.infrastructure.dynamo;

import com.fiap.mekano.execution.infrastructure.observability.Rastreamento;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.ExecucaoEvento;
import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.OrigemEvento;
import com.fiap.mekano.execution.domain.model.OutboxEvent;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.model.StatusOutboxEvent;
import com.fiap.mekano.execution.domain.model.TipoEventoExecucao;
import com.fiap.mekano.execution.domain.valueobject.Instantes;
import com.fiap.mekano.execution.domain.valueobject.PrioridadeExecucao;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Conversão entre o domínio e os itens DynamoDB (DATA_MODEL §2.5).
 */
final class ItemMapper {

    private ItemMapper() {
    }

    // ---------------------------------------------------------------- execucoes

    static Map<String, AttributeValue> paraItem(Execucao e, long versao, LocalDateTime agora) {
        Map<String, AttributeValue> item = new HashMap<>();
        Attr.putS(item, Attr.OS_UUID, e.getOsUuid());
        Attr.putS(item, Attr.EXECUCAO_UUID, e.getUuid());
        Attr.putS(item, Attr.STATUS, e.getStatus());
        Attr.putS(item, Attr.STATUS_ANTERIOR_PAUSA, e.getStatusAnteriorPausa());
        Attr.putS(item, Attr.FASE, e.getFase());
        item.put(Attr.PRIORIDADE, Attr.n(e.getPrioridade().getValor()));
        Attr.putS(item, Attr.CLIENTE_UUID, e.getClienteUuid());
        Attr.putS(item, Attr.VEICULO_UUID, e.getVeiculoUuid());
        Attr.putS(item, Attr.MECANICO_UUID, e.getMecanicoUuid());
        Attr.putS(item, Attr.DESCRICAO_PROBLEMA, e.getDescricaoProblema());
        Attr.putS(item, Attr.ULTIMA_OBSERVACAO, e.getUltimaObservacao());
        Attr.putS(item, Attr.MOTIVO_PAUSA, e.getMotivoPausa());
        Attr.putS(item, Attr.MOTIVO_CANCELAMENTO, e.getMotivoCancelamento());
        Attr.putS(item, Attr.ENTROU_EM, Instantes.formatar(e.getEntrouEm()));
        Attr.putS(item, Attr.DIAGNOSTICO_INICIADO_EM, Instantes.formatar(e.getDiagnosticoIniciadoEm()));
        Attr.putS(item, Attr.DIAGNOSTICO_FINALIZADO_EM, Instantes.formatar(e.getDiagnosticoFinalizadoEm()));
        Attr.putS(item, Attr.REPARO_INICIADO_EM, Instantes.formatar(e.getReparoIniciadoEm()));
        Attr.putS(item, Attr.FINALIZACAO_SOLICITADA_EM, Instantes.formatar(e.getFinalizacaoSolicitadaEm()));
        Attr.putS(item, Attr.FINALIZADA_EM, Instantes.formatar(e.getFinalizadaEm()));
        Attr.putS(item, Attr.CANCELADA_EM, Instantes.formatar(e.getCanceladaEm()));
        // Índice esparso: os atributos da fila só existem enquanto a OS está na fila.
        e.filaStatus().ifPresent(fila -> Attr.putS(item, Attr.FILA_STATUS, fila));
        e.filaOrdem().ifPresent(ordem -> Attr.putS(item, Attr.FILA_ORDEM, ordem));
        Attr.putS(item, Attr.FINALIZACAO_EVENT_ID, e.getFinalizacaoEventId());
        item.put(Attr.VERSION, Attr.n(versao));
        LocalDateTime criado = e.getCriadoEm() == null ? agora : e.getCriadoEm();
        Attr.putS(item, Attr.CREATED_AT, Instantes.formatar(criado));
        Attr.putS(item, Attr.UPDATED_AT, Instantes.formatar(agora));
        Attr.putS(item, Attr.CREATED_BY, Attr.OPERADOR_SISTEMA);
        Attr.putS(item, Attr.UPDATED_BY, Attr.OPERADOR_SISTEMA);
        return item;
    }

    static Execucao paraExecucao(Map<String, AttributeValue> item) {
        String statusAnterior = Attr.getS(item, Attr.STATUS_ANTERIOR_PAUSA);
        return Execucao.reconstitute(
                Attr.getUuid(item, Attr.EXECUCAO_UUID),
                Attr.getUuid(item, Attr.OS_UUID),
                Attr.getUuid(item, Attr.CLIENTE_UUID),
                Attr.getUuid(item, Attr.VEICULO_UUID),
                Attr.getS(item, Attr.DESCRICAO_PROBLEMA),
                StatusExecucao.valueOf(Attr.getS(item, Attr.STATUS)),
                FaseExecucao.valueOf(Attr.getS(item, Attr.FASE)),
                statusAnterior == null ? null : StatusExecucao.valueOf(statusAnterior),
                PrioridadeExecucao.de((int) Attr.getN(item, Attr.PRIORIDADE, PrioridadeExecucao.PADRAO)),
                Attr.getUuid(item, Attr.MECANICO_UUID),
                Attr.getS(item, Attr.MOTIVO_PAUSA),
                Attr.getS(item, Attr.ULTIMA_OBSERVACAO),
                Instantes.interpretar(Attr.getS(item, Attr.ENTROU_EM)),
                Instantes.interpretar(Attr.getS(item, Attr.DIAGNOSTICO_INICIADO_EM)),
                Instantes.interpretar(Attr.getS(item, Attr.DIAGNOSTICO_FINALIZADO_EM)),
                Instantes.interpretar(Attr.getS(item, Attr.REPARO_INICIADO_EM)),
                Instantes.interpretar(Attr.getS(item, Attr.FINALIZACAO_SOLICITADA_EM)),
                Instantes.interpretar(Attr.getS(item, Attr.FINALIZADA_EM)),
                Instantes.interpretar(Attr.getS(item, Attr.CANCELADA_EM)),
                Attr.getS(item, Attr.MOTIVO_CANCELAMENTO),
                Instantes.interpretar(Attr.getS(item, Attr.CREATED_AT)),
                item.containsKey(Attr.FILA_STATUS),
                Attr.getUuid(item, Attr.FINALIZACAO_EVENT_ID),
                Attr.getN(item, Attr.VERSION, 0));
    }

    // ---------------------------------------------------------------- execucao_eventos

    /**
     * Item do histórico. A chave de ordenação é {@code <ISO-8601 UTC>#<sequência>}; a sequência é a
     * versão da execução gravada (monotônica por OS) mais o índice dentro da transação, o que a
     * torna única mesmo com instantes iguais.
     */
    static Map<String, AttributeValue> paraItem(ExecucaoEvento ev, long versao, int indice) {
        Map<String, AttributeValue> item = new HashMap<>();
        Attr.putS(item, Attr.OS_UUID, ev.getOsUuid());
        Attr.putS(item, Attr.OCORRIDO_EM_SEQ,
                "%s#%010d-%02d".formatted(Instantes.formatar(ev.getOcorridoEm()), versao, indice));
        Attr.putS(item, Attr.EVENTO_UUID, ev.getUuid());
        Attr.putS(item, Attr.EXECUCAO_UUID, ev.getExecucaoUuid());
        Attr.putS(item, Attr.TIPO_EVENTO, ev.getTipoEvento());
        Attr.putS(item, Attr.ORIGEM, ev.getOrigem());
        Attr.putS(item, Attr.STATUS_ANTERIOR, ev.getStatusAnterior());
        Attr.putS(item, Attr.STATUS_NOVO, ev.getStatusNovo());
        Attr.putS(item, Attr.FASE_ANTERIOR, ev.getFaseAnterior());
        Attr.putS(item, Attr.FASE_NOVA, ev.getFaseNova());
        Attr.putS(item, Attr.OBSERVACAO, ev.getObservacao());
        Attr.putS(item, Attr.PAYLOAD, ev.getPayload());
        Attr.putS(item, Attr.OPERADOR, Attr.OPERADOR_SISTEMA);
        Attr.putS(item, Attr.OCORRIDO_EM, Instantes.formatar(ev.getOcorridoEm()));
        return item;
    }

    static ExecucaoEvento paraEvento(Map<String, AttributeValue> item) {
        return ExecucaoEvento.reconstitute(
                Attr.getUuid(item, Attr.EVENTO_UUID),
                Attr.getUuid(item, Attr.EXECUCAO_UUID),
                Attr.getUuid(item, Attr.OS_UUID),
                TipoEventoExecucao.valueOf(Attr.getS(item, Attr.TIPO_EVENTO)),
                enumOuNulo(StatusExecucao.class, Attr.getS(item, Attr.STATUS_ANTERIOR)),
                enumOuNulo(StatusExecucao.class, Attr.getS(item, Attr.STATUS_NOVO)),
                enumOuNulo(FaseExecucao.class, Attr.getS(item, Attr.FASE_ANTERIOR)),
                enumOuNulo(FaseExecucao.class, Attr.getS(item, Attr.FASE_NOVA)),
                OrigemEvento.valueOf(Attr.getS(item, Attr.ORIGEM)),
                Attr.getS(item, Attr.OBSERVACAO),
                Attr.getS(item, Attr.PAYLOAD),
                Instantes.interpretar(Attr.getS(item, Attr.OCORRIDO_EM)));
    }

    // ---------------------------------------------------------------- outbox_events

    static Map<String, AttributeValue> paraItem(OutboxEvent ev) {
        Map<String, AttributeValue> item = new HashMap<>();
        Attr.putS(item, Attr.EVENT_ID, ev.eventId());
        Attr.putS(item, Attr.AGGREGATE_ID, ev.aggregateId());
        Attr.putS(item, Attr.EVENT_TYPE, ev.eventType());
        Attr.putS(item, Attr.PAYLOAD, ev.payload());
        Attr.putS(item, Attr.STATUS, ev.status());
        if (ev.status() == StatusOutboxEvent.PENDING) {
            // Índice esparso gsi_pendentes: o atributo só existe enquanto o evento está pendente.
            Attr.putS(item, Attr.STATUS_PENDENTE, StatusOutboxEvent.PENDING);
        }
        item.put(Attr.ATTEMPTS, Attr.n(ev.attempts()));
        Attr.putS(item, Attr.LAST_ERROR, ev.lastError());
        Attr.putS(item, Attr.CREATED_AT, Instantes.formatar(ev.createdAt()));
        Attr.putS(item, Attr.PUBLISHED_AT, Instantes.formatar(ev.publishedAt()));
        Attr.putS(item, Attr.TRACE_PARENT,
                ev.traceParent() != null ? ev.traceParent() : Rastreamento.traceparentAtual());
        Attr.putS(item, Attr.CORRELATION_ID,
                ev.correlationId() != null ? ev.correlationId() : Rastreamento.correlacaoAtual());
        return item;
    }

    static OutboxEvent paraOutbox(Map<String, AttributeValue> item) {
        return new OutboxEvent(
                Attr.getUuid(item, Attr.EVENT_ID),
                Attr.getUuid(item, Attr.AGGREGATE_ID),
                Attr.getS(item, Attr.EVENT_TYPE),
                Attr.getS(item, Attr.PAYLOAD),
                StatusOutboxEvent.valueOf(Attr.getS(item, Attr.STATUS)),
                (int) Attr.getN(item, Attr.ATTEMPTS, 0),
                Attr.getS(item, Attr.LAST_ERROR),
                Instantes.interpretar(Attr.getS(item, Attr.CREATED_AT)),
                Instantes.interpretar(Attr.getS(item, Attr.PUBLISHED_AT)),
                Attr.getS(item, Attr.TRACE_PARENT),
                Attr.getS(item, Attr.CORRELATION_ID));
    }

    private static <E extends Enum<E>> E enumOuNulo(Class<E> tipo, String valor) {
        return valor == null ? null : Enum.valueOf(tipo, valor);
    }
}
