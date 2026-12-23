package com.fiap.mekano.execution.rest.security;

/**
 * Perfis aceitos no claim {@code groups} do JWT (SECURITY.md §2.1, RN-046).
 *
 * <p>O administrador herda mecânico e recepção: ele aparece explicitamente nas listas de
 * {@code @RolesAllowed} onde a matriz marca herança (H).</p>
 */
public final class Perfis {

    /** Recepcionista. */
    public static final String RECEPCIONISTA = "recepcionista";

    /** Mecânico. */
    public static final String MECANICO = "mecanico";

    /** Administrador (herda mecânico, recepção e almoxarife). */
    public static final String ADMINISTRADOR = "administrador";

    /** Token de serviço do OS Service. */
    public static final String SERVICO_OS = "service:os";

    private Perfis() {
    }
}
