package br.com.evoluamais.service;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class LimiteTentativasLoginTest {
    private final Instant t0 = Instant.parse("2026-12-01T12:00:00Z");

    @Test void bloqueiaEmailAposFalhasEIgnoraMaiusculas() {
        var limite = new LimiteTentativasLogin(3, 100, Duration.ofMinutes(15));
        for (int i = 0; i < 2; i++) limite.registrarFalha("Aluno@Ex.com", "1.1.1.1", t0);
        assertEquals(0, limite.segundosBloqueado("aluno@ex.com", "1.1.1.1", t0));
        limite.registrarFalha(" aluno@ex.com ", "2.2.2.2", t0);
        assertEquals(900, limite.segundosBloqueado("ALUNO@EX.COM", "3.3.3.3", t0));
        assertEquals(0, limite.segundosBloqueado("outro@ex.com", "3.3.3.3", t0));
        assertEquals(0, limite.segundosBloqueado("aluno@ex.com", "1.1.1.1", t0.plus(Duration.ofMinutes(15))));
    }

    @Test void bloqueiaIpComVariosEmails() {
        var limite = new LimiteTentativasLogin(100, 3, Duration.ofMinutes(15));
        for (int i = 0; i < 3; i++) limite.registrarFalha("a" + i + "@ex.com", "9.9.9.9", t0);
        assertTrue(limite.segundosBloqueado("novo@ex.com", "9.9.9.9", t0.plusSeconds(60)) > 0);
        assertEquals(0, limite.segundosBloqueado("novo@ex.com", "8.8.8.8", t0));
    }

    @Test void sucessoZeraContadorDoEmail() {
        var limite = new LimiteTentativasLogin(2, 100, Duration.ofMinutes(15));
        limite.registrarFalha("a@ex.com", "1.1.1.1", t0);
        limite.registrarSucesso("A@EX.COM");
        limite.registrarFalha("a@ex.com", "1.1.1.1", t0);
        assertEquals(0, limite.segundosBloqueado("a@ex.com", "1.1.1.1", t0));
    }
}
