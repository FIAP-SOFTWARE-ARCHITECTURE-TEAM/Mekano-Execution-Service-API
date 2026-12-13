package com.fiap.mekano.execution.rest.dto;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Requisição de retomada da execução pausada.
 */
@Getter
@Setter
@NoArgsConstructor
public class RetomarExecucaoRequest {

    @Size(max = 1000, message = "observacao deve ter no máximo 1000 caracteres")
    private String observacao;
}
