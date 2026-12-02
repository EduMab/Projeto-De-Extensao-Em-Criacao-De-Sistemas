package br.com.evoluamais.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TemasRecomendacaoTest {
    @Test void separaTemasDoTexto() {
        var s = TemasRecomendacao.separar("""
                Você errou questões de divisão.
                Estude 30 minutos por dia.

                Temas para pesquisar:
                - divisão com potências de 10
                - "Classes gramaticais".
                - divisão com potências de 10
                """);
        assertEquals("Você errou questões de divisão.\nEstude 30 minutos por dia.", s.texto());
        assertEquals(List.of("divisão com potências de 10", "Classes gramaticais"), s.temas());
    }

    @Test void aceitaMarkdownNumeracaoETemasNaMesmaLinha() {
        var s = TemasRecomendacao.separar("Texto.\n**Temas para pesquisar:** frações; regra de três\n1) porcentagem\n2. juros simples\n3) ondas\n4) ótica");
        assertEquals("Texto.", s.texto());
        assertEquals(List.of("frações", "regra de três", "porcentagem", "juros simples"), s.temas(), "no máximo 4");
    }

    @Test void paraNoPrimeiroTextoQueNaoEItemEIgnoraTemaGrande() {
        var s = TemasRecomendacao.separar("A.\nTemas para pesquisar:\n- " + "x".repeat(61) + "\n- geometria\nBons estudos!");
        assertEquals(List.of("geometria"), s.temas());
    }

    @Test void semSecaoDevolveTextoInteiro() {
        var s = TemasRecomendacao.separar("  Só a recomendação.  ");
        assertEquals("Só a recomendação.", s.texto());
        assertTrue(s.temas().isEmpty());
        assertEquals("", TemasRecomendacao.separar(null).texto());
    }
}
