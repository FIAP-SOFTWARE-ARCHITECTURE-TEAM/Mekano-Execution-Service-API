package com.fiap.mekano.execution.application.service;

import com.fiap.mekano.execution.domain.port.out.RelogioPort;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * Implementação de relógio baseada no horário do sistema, sempre em UTC (API_CONTRACTS §6.1).
 */
@ApplicationScoped
public class RelogioSistema implements RelogioPort {

    @Override
    public LocalDateTime agora() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }
}
