package com.fiap.mekano.execution.application.event;

import com.fiap.mekano.execution.domain.model.Execucao;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Payload do evento {@code ExecucaoFinalizada} publicado em {@code os-inbound.fifo}.
 *
 * <p>O JSON segue o schema {@code docs/events/schemas/ExecucaoFinalizada.json}. A serialização é
 * feita sem dependência de framework para manter a camada de aplicação independente.</p>
 *
 * @param eventId       identidade do evento (também {@code MessageDeduplicationId})
 * @param osUuid        identificador da OS
 * @param execucaoUuid  identificador da execução
 * @param mecanicoUuid  mecânico responsável (pode ser nulo)
 * @param observacao    observação final (pode ser nula)
 * @param finalizadaEm  instante da solicitação de finalização
 * @param occurredAt    instante do evento
 */
public record ExecucaoFinalizadaPayload(UUID eventId,
                                        UUID osUuid,
                                        UUID execucaoUuid,
                                        UUID mecanicoUuid,
                                        String observacao,
                                        LocalDateTime finalizadaEm,
                                        LocalDateTime occurredAt) {

    /** Tipo do evento publicado. */
    public static final String EVENT_TYPE = "ExecucaoFinalizada";

    /** Versão do contrato do evento. */
    public static final String VERSION = "1.0";

    /**
     * Monta o payload a partir da execução já em {@code FINALIZACAO_SOLICITADA}.
     *
     * @param execucao   execução finalizada localmente
     * @param eventId    identidade do evento
     * @param observacao observação final
     * @param agora      instante do evento
     * @return payload pronto para serialização
     */
    public static ExecucaoFinalizadaPayload de(Execucao execucao,
                                               UUID eventId,
                                               String observacao,
                                               LocalDateTime agora) {
        LocalDateTime solicitadaEm = execucao.getFinalizacaoSolicitadaEm() == null
                ? agora
                : execucao.getFinalizacaoSolicitadaEm();
        return new ExecucaoFinalizadaPayload(eventId, execucao.getOsUuid(), execucao.getUuid(),
                execucao.getMecanicoUuid(), observacao, solicitadaEm, agora);
    }

    /**
     * Serializa o evento no formato JSON consumido pelo OS Service.
     *
     * @return JSON do evento
     */
    public String toJson() {
        return new StringBuilder(256)
                .append('{')
                .append("\"eventId\":").append(texto(eventId == null ? null : eventId.toString())).append(',')
                .append("\"eventType\":").append(texto(EVENT_TYPE)).append(',')
                .append("\"version\":").append(texto(VERSION)).append(',')
                .append("\"osUuid\":").append(texto(osUuid == null ? null : osUuid.toString())).append(',')
                .append("\"execucaoUuid\":").append(texto(execucaoUuid == null ? null : execucaoUuid.toString())).append(',')
                .append("\"mecanicoUuid\":").append(texto(mecanicoUuid == null ? null : mecanicoUuid.toString())).append(',')
                .append("\"observacao\":").append(texto(observacao)).append(',')
                .append("\"finalizadaEm\":").append(texto(instante(finalizadaEm))).append(',')
                .append("\"occurredAt\":").append(texto(instante(occurredAt)))
                .append('}')
                .toString();
    }

    private static String instante(LocalDateTime valor) {
        return valor == null ? null : valor.toString();
    }

    private static String texto(String valor) {
        if (valor == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder(valor.length() + 2).append('"');
        for (int i = 0; i < valor.length(); i++) {
            char c = valor.charAt(i);
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '"' -> sb.append("\\\"");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }
}
