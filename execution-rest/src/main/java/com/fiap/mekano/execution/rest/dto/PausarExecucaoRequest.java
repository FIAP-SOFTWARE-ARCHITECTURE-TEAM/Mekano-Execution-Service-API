package com.fiap.mekano.execution.rest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Requisição de pausa local da execução.
 */
@Getter
@Setter
@NoArgsConstructor
public class PausarExecucaoRequest {

    @NotBlank(message = "motivo é obrigatório")
    @Size(max = 255, message = "motivo deve ter no máximo 255 caracteres")
    private String motivo;
}
