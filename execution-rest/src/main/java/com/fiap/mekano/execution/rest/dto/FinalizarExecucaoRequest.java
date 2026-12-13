package com.fiap.mekano.execution.rest.dto;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Requisição de finalização do reparo.
 */
@Getter
@Setter
@NoArgsConstructor
public class FinalizarExecucaoRequest {

    @Size(max = 1000, message = "observacao deve ter no máximo 1000 caracteres")
    private String observacao;
}
