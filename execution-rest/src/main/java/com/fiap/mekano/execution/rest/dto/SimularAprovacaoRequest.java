package com.fiap.mekano.execution.rest.dto;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Requisição de simulação de aprovação do orçamento (dev/test).
 */
@Getter
@Setter
@NoArgsConstructor
public class SimularAprovacaoRequest {

    @Size(max = 1000, message = "observacao deve ter no máximo 1000 caracteres")
    private String observacao;
}
