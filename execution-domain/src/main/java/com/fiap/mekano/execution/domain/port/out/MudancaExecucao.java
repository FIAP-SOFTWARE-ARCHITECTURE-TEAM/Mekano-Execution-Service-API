package com.fiap.mekano.execution.domain.port.out;

import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.ExecucaoEvento;
import com.fiap.mekano.execution.domain.model.OutboxEvent;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Unidade atômica de gravação do Execution (RN-051): a execução, o histórico, a saída do outbox e
 * a marca de idempotência de entrada vão na mesma {@code TransactWriteItems}.
 *
 * @param execucao  execução criada ou alterada (pode ser nula quando só se marca o evento)
 * @param eventos   histórico imutável gerado pela mudança
 * @param outbox    eventos de saída gerados pela mudança
 * @param processado marca de idempotência do evento de entrada (pode ser nula)
 * @param reenfileirar {@code eventId} de eventos já existentes no outbox a recolocar como pendentes
 *                  (RN-008), na mesma transação da mudança
 * @param agora     instante da gravação (carimbo {@code UPDATED_AT})
 */
public record MudancaExecucao(Execucao execucao,
                              List<ExecucaoEvento> eventos,
                              List<OutboxEvent> outbox,
                              EventoProcessado processado,
                              List<UUID> reenfileirar,
                              LocalDateTime agora) {

    /**
     * Mudança sem reenfileiramento de outbox.
     *
     * @param execucao   execução
     * @param eventos    histórico
     * @param outbox     saída do outbox
     * @param processado marca de idempotência (pode ser nula)
     * @param agora      instante
     */
    public MudancaExecucao(Execucao execucao,
                           List<ExecucaoEvento> eventos,
                           List<OutboxEvent> outbox,
                           EventoProcessado processado,
                           LocalDateTime agora) {
        this(execucao, eventos, outbox, processado, List.of(), agora);
    }

    /**
     * Identidade do evento de entrada já aplicado.
     *
     * @param eventoId identidade (o {@code eventId})
     * @param tipo     tipo do evento
     */
    public record EventoProcessado(UUID eventoId, String tipo) {
    }

    /**
     * Normaliza listas nulas.
     */
    public MudancaExecucao {
        eventos = eventos == null ? List.of() : List.copyOf(eventos);
        outbox = outbox == null ? List.of() : List.copyOf(outbox);
        reenfileirar = reenfileirar == null ? List.of() : List.copyOf(reenfileirar);
    }

    /**
     * Mudança de comando que também recoloca um evento existente do outbox como pendente.
     *
     * @param execucao execução (pode ser nula quando o estado não muda)
     * @param eventos  histórico
     * @param eventId  evento do outbox a reenfileirar
     * @param agora    instante
     * @return mudança
     */
    public static MudancaExecucao comReenfileiramento(Execucao execucao,
                                                      List<ExecucaoEvento> eventos,
                                                      UUID eventId,
                                                      LocalDateTime agora) {
        return new MudancaExecucao(execucao, eventos, List.of(), null, List.of(eventId), agora);
    }

    /**
     * Mudança de comando da API (sem evento de entrada).
     *
     * @param execucao execução
     * @param eventos  histórico
     * @param outbox   saída do outbox
     * @param agora    instante
     * @return mudança
     */
    public static MudancaExecucao comando(Execucao execucao,
                                          List<ExecucaoEvento> eventos,
                                          List<OutboxEvent> outbox,
                                          LocalDateTime agora) {
        return new MudancaExecucao(execucao, eventos, outbox, null, List.of(), agora);
    }
}
