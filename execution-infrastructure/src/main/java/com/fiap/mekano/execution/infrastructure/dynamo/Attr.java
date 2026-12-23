package com.fiap.mekano.execution.infrastructure.dynamo;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

import java.util.Map;
import java.util.UUID;

/**
 * Nomes dos atributos DynamoDB (em maiúsculas, como no DATA_MODEL) e utilitários de leitura e
 * escrita de {@link AttributeValue}.
 */
final class Attr {

    static final String OS_UUID = "OS_UUID";
    static final String EXECUCAO_UUID = "EXECUCAO_UUID";
    static final String STATUS = "STATUS";
    static final String STATUS_ANTERIOR_PAUSA = "STATUS_ANTERIOR_PAUSA";
    static final String FASE = "FASE";
    static final String PRIORIDADE = "PRIORIDADE";
    static final String CLIENTE_UUID = "CLIENTE_UUID";
    static final String VEICULO_UUID = "VEICULO_UUID";
    static final String MECANICO_UUID = "MECANICO_UUID";
    static final String DESCRICAO_PROBLEMA = "DESCRICAO_PROBLEMA";
    static final String ULTIMA_OBSERVACAO = "ULTIMA_OBSERVACAO";
    static final String MOTIVO_PAUSA = "MOTIVO_PAUSA";
    static final String MOTIVO_CANCELAMENTO = "MOTIVO_CANCELAMENTO";
    static final String ENTROU_EM = "ENTROU_EM";
    static final String DIAGNOSTICO_INICIADO_EM = "DIAGNOSTICO_INICIADO_EM";
    static final String DIAGNOSTICO_FINALIZADO_EM = "DIAGNOSTICO_FINALIZADO_EM";
    static final String REPARO_INICIADO_EM = "REPARO_INICIADO_EM";
    static final String FINALIZACAO_SOLICITADA_EM = "FINALIZACAO_SOLICITADA_EM";
    static final String FINALIZADA_EM = "FINALIZADA_EM";
    static final String CANCELADA_EM = "CANCELADA_EM";
    static final String FILA_STATUS = "FILA_STATUS";
    static final String FILA_ORDEM = "FILA_ORDEM";
    static final String FINALIZACAO_EVENT_ID = "FINALIZACAO_EVENT_ID";
    static final String VERSION = "VERSION";
    static final String CREATED_AT = "CREATED_AT";
    static final String UPDATED_AT = "UPDATED_AT";
    static final String CREATED_BY = "CREATED_BY";
    static final String UPDATED_BY = "UPDATED_BY";

    static final String OCORRIDO_EM_SEQ = "OCORRIDO_EM_SEQ";
    static final String EVENTO_UUID = "EVENTO_UUID";
    static final String TIPO_EVENTO = "TIPO_EVENTO";
    static final String ORIGEM = "ORIGEM";
    static final String STATUS_ANTERIOR = "STATUS_ANTERIOR";
    static final String STATUS_NOVO = "STATUS_NOVO";
    static final String FASE_ANTERIOR = "FASE_ANTERIOR";
    static final String FASE_NOVA = "FASE_NOVA";
    static final String OBSERVACAO = "OBSERVACAO";
    static final String PAYLOAD = "PAYLOAD";
    static final String OPERADOR = "OPERADOR";
    static final String OCORRIDO_EM = "OCORRIDO_EM";

    static final String EVENT_ID = "EVENT_ID";
    static final String AGGREGATE_ID = "AGGREGATE_ID";
    static final String EVENT_TYPE = "EVENT_TYPE";
    static final String STATUS_PENDENTE = "STATUS_PENDENTE";
    static final String ATTEMPTS = "ATTEMPTS";
    static final String LAST_ERROR = "LAST_ERROR";
    static final String PUBLISHED_AT = "PUBLISHED_AT";
    static final String TTL = "TTL";
    static final String TRACE_PARENT = "TRACE_PARENT";
    static final String CORRELATION_ID = "CORRELATION_ID";

    static final String EVENTO_ID = "EVENTO_ID";
    static final String PROCESSADO_EM = "PROCESSADO_EM";

    /** Operador gravado na auditoria: hoje sempre {@code system} (DATA_MODEL §2.5.1). */
    static final String OPERADOR_SISTEMA = "system";

    private Attr() {
    }

    static AttributeValue s(String valor) {
        return AttributeValue.builder().s(valor).build();
    }

    static AttributeValue n(long valor) {
        return AttributeValue.builder().n(Long.toString(valor)).build();
    }

    static void putS(Map<String, AttributeValue> item, String nome, Object valor) {
        if (valor != null && !valor.toString().isEmpty()) {
            item.put(nome, s(valor.toString()));
        }
    }

    static String getS(Map<String, AttributeValue> item, String nome) {
        AttributeValue valor = item.get(nome);
        return valor == null || valor.s() == null ? null : valor.s();
    }

    static UUID getUuid(Map<String, AttributeValue> item, String nome) {
        String valor = getS(item, nome);
        return valor == null ? null : UUID.fromString(valor);
    }

    static long getN(Map<String, AttributeValue> item, String nome, long padrao) {
        AttributeValue valor = item.get(nome);
        return valor == null || valor.n() == null ? padrao : Long.parseLong(valor.n());
    }
}
