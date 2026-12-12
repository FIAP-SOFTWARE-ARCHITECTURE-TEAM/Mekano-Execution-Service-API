package com.fiap.mekano.execution.domain.model;

import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Evento imutável do histórico de execução ({@code execucao_eventos}).
 *
 * <p>É append-only: nunca é atualizado nem removido. Cada transição do aggregate grava uma
 * linha na mesma transação da mudança de estado.</p>
 */
@Getter
@Builder(access = AccessLevel.PRIVATE)
public class ExecucaoEvento {

    private Long id;
    private UUID uuid;
    private UUID execucaoUuid;
    private UUID osUuid;
    private TipoEventoExecucao tipoEvento;
    private StatusExecucao statusAnterior;
    private StatusExecucao statusNovo;
    private FaseExecucao faseAnterior;
    private FaseExecucao faseNova;
    private OrigemEvento origem;
    private String observacao;
    private String payload;
    private LocalDateTime ocorridoEm;

    /**
     * Registra um novo evento de histórico.
     *
     * @param execucaoUuid    identificador da execução
     * @param osUuid          identificador da OS
     * @param tipoEvento      tipo do evento
     * @param statusAnterior  status antes da transição (pode ser nulo)
     * @param statusNovo      status após a transição (pode ser nulo)
     * @param faseAnterior    fase antes da transição (pode ser nula)
     * @param faseNova        fase após a transição (pode ser nula)
     * @param origem          origem do evento
     * @param observacao      observação livre (pode ser nula)
     * @param payload         payload JSON (pode ser nulo)
     * @param ocorridoEm      instante do evento
     * @return evento pronto para persistência
     */
    public static ExecucaoEvento registrar(UUID execucaoUuid,
                                           UUID osUuid,
                                           TipoEventoExecucao tipoEvento,
                                           StatusExecucao statusAnterior,
                                           StatusExecucao statusNovo,
                                           FaseExecucao faseAnterior,
                                           FaseExecucao faseNova,
                                           OrigemEvento origem,
                                           String observacao,
                                           String payload,
                                           LocalDateTime ocorridoEm) {
        return ExecucaoEvento.builder()
                .uuid(UUID.randomUUID())
                .execucaoUuid(execucaoUuid)
                .osUuid(osUuid)
                .tipoEvento(tipoEvento)
                .statusAnterior(statusAnterior)
                .statusNovo(statusNovo)
                .faseAnterior(faseAnterior)
                .faseNova(faseNova)
                .origem(origem)
                .observacao(observacao)
                .payload(payload)
                .ocorridoEm(ocorridoEm)
                .build();
    }

    /**
     * Reconstitui um evento já persistido.
     *
     * @param id             chave primária
     * @param uuid           UUID público
     * @param execucaoUuid   identificador da execução
     * @param osUuid         identificador da OS
     * @param tipoEvento     tipo do evento
     * @param statusAnterior status anterior
     * @param statusNovo     status novo
     * @param faseAnterior   fase anterior
     * @param faseNova       fase nova
     * @param origem         origem
     * @param observacao     observação
     * @param payload        payload JSON
     * @param ocorridoEm     instante do evento
     * @return evento reconstituído
     */
    public static ExecucaoEvento reconstitute(Long id,
                                              UUID uuid,
                                              UUID execucaoUuid,
                                              UUID osUuid,
                                              TipoEventoExecucao tipoEvento,
                                              StatusExecucao statusAnterior,
                                              StatusExecucao statusNovo,
                                              FaseExecucao faseAnterior,
                                              FaseExecucao faseNova,
                                              OrigemEvento origem,
                                              String observacao,
                                              String payload,
                                              LocalDateTime ocorridoEm) {
        return ExecucaoEvento.builder()
                .id(id)
                .uuid(uuid)
                .execucaoUuid(execucaoUuid)
                .osUuid(osUuid)
                .tipoEvento(tipoEvento)
                .statusAnterior(statusAnterior)
                .statusNovo(statusNovo)
                .faseAnterior(faseAnterior)
                .faseNova(faseNova)
                .origem(origem)
                .observacao(observacao)
                .payload(payload)
                .ocorridoEm(ocorridoEm)
                .build();
    }
}
