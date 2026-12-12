package com.fiap.mekano.execution.rest.dto;

import com.fiap.mekano.execution.domain.model.OrigemEvento;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.model.TipoEventoExecucao;

import java.time.LocalDateTime;

/**
 * Item do histórico de uma execução.
 */
public record HistoricoItemResponse(TipoEventoExecucao tipoEvento,
                                    StatusExecucao statusAnterior,
                                    StatusExecucao statusNovo,
                                    OrigemEvento origem,
                                    String observacao,
                                    LocalDateTime ocorridoEm) {
}
