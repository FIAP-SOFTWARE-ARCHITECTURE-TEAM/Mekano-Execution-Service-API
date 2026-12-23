package com.fiap.mekano.execution.rest;

import org.jose4j.jws.AlgorithmIdentifiers;
import org.jose4j.jws.JsonWebSignature;
import org.jose4j.jwt.JwtClaims;
import org.jose4j.jwt.NumericDate;

import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/**
 * Emite JWT EdDSA de teste com o par de chaves descartável cuja parte pública está em
 * {@code %test.mp.jwt.verify.publickey}; imita o contrato de SECURITY.md §1.1.
 */
final class TokensTeste {

    private static final String PRIVADA_PKCS8 =
            "MC4CAQAwBQYDK2VwBCIEIAVVwd1AsP7+xIP7LXCYpi8hkoTnND9R9crQpGAQEs9s";
    private static final String OUTRA_PRIVADA_PKCS8 =
            "MC4CAQAwBQYDK2VwBCIEIAgazBtWilk0uPbRBa4/KvRNNsYKn+kvsNl77cXN6g3C";

    private TokensTeste() {
    }

    static String token(String perfil) {
        return token(perfil, "mekano-api", "mekano-api", 900, PRIVADA_PKCS8);
    }

    static String tokenAssinadoPorOutraChave(String perfil) {
        return token(perfil, "mekano-api", "mekano-api", 900, OUTRA_PRIVADA_PKCS8);
    }

    static String token(String perfil, String emissor, String audiencia, long validadeSegundos) {
        return token(perfil, emissor, audiencia, validadeSegundos, PRIVADA_PKCS8);
    }

    private static String token(String perfil, String emissor, String audiencia, long validadeSegundos,
                                String chave) {
        try {
            PrivateKey privada = KeyFactory.getInstance("Ed25519")
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(chave)));
            JwtClaims claims = new JwtClaims();
            claims.setIssuer(emissor);
            claims.setAudience(audiencia);
            claims.setSubject(UUID.randomUUID().toString());
            claims.setStringClaim("name", "Usuario Teste");
            claims.setStringListClaim("groups", List.of(perfil));
            claims.setGeneratedJwtId();
            NumericDate agora = NumericDate.now();
            claims.setIssuedAt(agora);
            claims.setNotBefore(NumericDate.fromSeconds(agora.getValue() - 5));
            claims.setExpirationTime(NumericDate.fromSeconds(agora.getValue() + validadeSegundos));
            JsonWebSignature jws = new JsonWebSignature();
            jws.setPayload(claims.toJson());
            jws.setAlgorithmHeaderValue(AlgorithmIdentifiers.EDDSA);
            jws.setHeader("typ", "JWT");
            jws.setKey(privada);
            return jws.getCompactSerialization();
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao emitir o token de teste", ex);
        }
    }
}
