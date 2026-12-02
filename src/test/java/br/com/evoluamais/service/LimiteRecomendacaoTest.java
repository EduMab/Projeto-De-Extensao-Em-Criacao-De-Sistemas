package br.com.evoluamais.service;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class LimiteRecomendacaoTest {
    @Test void bloqueiaDentroDoIntervaloEPorEstudante() {
        var limite = new LimiteRecomendacao(Duration.ofSeconds(30));
        var t0 = Instant.parse("2026-12-01T12:00:00Z");
        assertTrue(limite.permitir(1, t0));
        assertFalse(limite.permitir(1, t0.plusSeconds(10)));
        assertEquals(20, limite.segundosRestantes(1, t0.plusSeconds(10)));
        assertTrue(limite.permitir(2, t0.plusSeconds(10)));
        assertTrue(limite.permitir(1, t0.plusSeconds(30)));
        assertEquals(0, limite.segundosRestantes(3, t0));
    }
}
