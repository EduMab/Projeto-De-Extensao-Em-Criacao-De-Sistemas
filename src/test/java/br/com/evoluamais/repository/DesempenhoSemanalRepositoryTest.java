package br.com.evoluamais.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.DriverManager;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DesempenhoSemanalRepositoryTest {
    private DesempenhoSemanalRepository repo;

    @BeforeEach void preparar() throws Exception {
        String url = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1";
        repo = new DesempenhoSemanalRepository(() -> DriverManager.getConnection(url));
        try (var c = DriverManager.getConnection(url); var s = c.createStatement()) {
            s.execute("CREATE TABLE estudante(id_estudante INT PRIMARY KEY,objetivo_prova VARCHAR(20))");
            s.execute("INSERT INTO estudante VALUES(1,'ETEC'),(2,NULL),(3,'FUVEST')");
            s.execute("CREATE TABLE prova(id_prova INT PRIMARY KEY,edicao VARCHAR(80))");
            s.execute("INSERT INTO prova VALUES(1,'2024-1')");
            s.execute("CREATE TABLE questao(id_questao INT PRIMARY KEY,id_prova INT,numero_original INT,enunciado CLOB)");
            for (int i = 1; i <= 20; i++) {
                String texto = i == 1 ? "Texto   com\n\nespaços " + "x".repeat(500) : "Questão " + i;
                s.execute("INSERT INTO questao VALUES(" + i + ",1," + i + ",'" + texto + "')");
            }
            s.execute("CREATE TABLE simulado_diario(id_simulado BIGINT PRIMARY KEY,id_estudante INT,tipo VARCHAR(20))");
            s.execute("INSERT INTO simulado_diario VALUES(10,1,'ETEC'),(11,1,'FUVEST'),(12,2,'ETEC')");
            s.execute("CREATE TABLE simulado_diario_questao(id_simulado BIGINT,posicao INT,id_questao INT,acertou INT,respondida_em TIMESTAMP)");
            // Estudante 1, ETEC: 16 respondidas (2 acertos, 14 erros) e 1 sem resposta.
            for (int i = 1; i <= 16; i++) {
                s.execute("INSERT INTO simulado_diario_questao VALUES(10," + i + "," + i + "," + (i <= 2 ? 1 : 0)
                        + ",TIMESTAMP '2026-11-30 10:00:00' + INTERVAL '" + i + "' MINUTE)");
            }
            s.execute("INSERT INTO simulado_diario_questao VALUES(10,17,17,NULL,NULL)");
            // Simulado de outro objetivo nao entra no resumo ETEC.
            s.execute("INSERT INTO simulado_diario_questao VALUES(11,1,18,0,CURRENT_TIMESTAMP)");
        }
    }

    @Test void resumeSomenteOObjetivoAtualELimitaErros() throws Exception {
        var resumo = repo.resumo(1);
        assertEquals("ETEC", resumo.tipo());
        assertEquals(16, resumo.respondidas());
        assertEquals(2, resumo.acertos());
        assertEquals(12.5, resumo.percentual(), 0.0001);
        assertEquals(DesempenhoSemanalRepository.LIMITE_ERROS, resumo.erros().size());
        assertEquals(16, resumo.erros().get(0).numero(), "erros mais recentes primeiro");
        assertEquals("2024-1", resumo.erros().get(0).edicao());
    }

    @Test void objetivoNuloUsaEtecESemRespostasDevolveZero() throws Exception {
        var resumo = repo.resumo(2);
        assertEquals("ETEC", resumo.tipo());
        assertEquals(0, resumo.respondidas());
        assertEquals(0, resumo.percentual());
        assertTrue(resumo.erros().isEmpty());
        assertEquals(0, repo.resumo(3).respondidas());
    }

    @Test void trechoNormalizaEspacosETrunca() {
        String trecho = DesempenhoSemanalRepository.trecho("Texto   com\n\nespaços " + "x".repeat(500));
        assertTrue(trecho.startsWith("Texto com espaços x"));
        assertEquals(DesempenhoSemanalRepository.LIMITE_TEXTO + 3, trecho.length());
        assertEquals("", DesempenhoSemanalRepository.trecho(null));
    }
}
