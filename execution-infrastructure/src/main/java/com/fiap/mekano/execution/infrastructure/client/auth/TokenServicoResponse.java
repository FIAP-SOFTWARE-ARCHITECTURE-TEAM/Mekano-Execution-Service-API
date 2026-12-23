package com.fiap.mekano.execution.infrastructure.client.auth;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Resposta {@code 200} do login de serviço.
 *
 * @param accessToken JWT emitido
 * @param tokenType   tipo do token ({@code Bearer})
 * @param expiresIn   validade em segundos (900)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TokenServicoResponse(@JsonProperty("access_token") String accessToken,
                                   @JsonProperty("token_type") String tokenType,
                                   @JsonProperty("expires_in") Long expiresIn) {

    @Override
    public String toString() {
        return "TokenServicoResponse[tokenType=" + tokenType + ", expiresIn=" + expiresIn + "]";
    }
}
