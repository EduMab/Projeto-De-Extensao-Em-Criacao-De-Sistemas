package br.com.evoluamais.repository;

import br.com.evoluamais.config.ConexaoBanco;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Le as respostas dos simulados semanais (tabelas simulado_diario*), que e
 * onde o estudante responde hoje. A tabela resposta guarda apenas o fluxo
 * legado do MVP.
 */
public class DesempenhoSemanalRepository {

    static final int LIMITE_ERROS = 12;
    static final int LIMITE_TEXTO = 400;

    @FunctionalInterface
    public interface Conexoes { Connection abrir() throws SQLException; }

    public record ErroQuestao(String edicao, Integer numero, String trecho) {}

    public record Resumo(String tipo, int respondidas, int acertos, List<ErroQuestao> erros) {
        public double percentual() {
            return respondidas == 0 ? 0 : acertos * 100.0 / respondidas;
        }
    }

    private final Conexoes conexoes;

    public DesempenhoSemanalRepository() { this(ConexaoBanco::conectar); }

    public DesempenhoSemanalRepository(Conexoes conexoes) { this.conexoes = conexoes; }

    public Resumo resumo(int idEstudante) throws SQLException {
        try (Connection c = conexoes.abrir()) {
            String tipo = "ETEC";
            try (var s = c.prepareStatement("SELECT objetivo_prova FROM estudante WHERE id_estudante=?")) {
                s.setInt(1, idEstudante);
                try (var r = s.executeQuery()) {
                    if (r.next() && r.getString(1) != null && !r.getString(1).isBlank()) tipo = r.getString(1);
                }
            }

            int respondidas = 0;
            int acertos = 0;
            try (var s = c.prepareStatement("""
                    SELECT COUNT(*) total,
                           COALESCE(SUM(CASE WHEN sdq.acertou=1 THEN 1 ELSE 0 END),0) acertos
                    FROM simulado_diario_questao sdq
                    JOIN simulado_diario sd ON sd.id_simulado=sdq.id_simulado
                    WHERE sd.id_estudante=? AND sd.tipo=? AND sdq.acertou IS NOT NULL
                    """)) {
                s.setInt(1, idEstudante);
                s.setString(2, tipo);
                try (var r = s.executeQuery()) {
                    if (r.next()) {
                        respondidas = r.getInt("total");
                        acertos = r.getInt("acertos");
                    }
                }
            }

            List<ErroQuestao> erros = new ArrayList<>();
            if (respondidas > acertos) {
                try (var s = c.prepareStatement("""
                        SELECT p.edicao, q.numero_original, q.enunciado
                        FROM simulado_diario_questao sdq
                        JOIN simulado_diario sd ON sd.id_simulado=sdq.id_simulado
                        JOIN questao q ON q.id_questao=sdq.id_questao
                        JOIN prova p ON p.id_prova=q.id_prova
                        WHERE sd.id_estudante=? AND sd.tipo=? AND sdq.acertou=0
                        ORDER BY sdq.respondida_em DESC, sdq.id_simulado DESC, sdq.posicao
                        LIMIT %d
                        """.formatted(LIMITE_ERROS))) {
                    s.setInt(1, idEstudante);
                    s.setString(2, tipo);
                    try (var r = s.executeQuery()) {
                        while (r.next()) {
                            Object numero = r.getObject("numero_original");
                            erros.add(new ErroQuestao(
                                    r.getString("edicao"),
                                    numero instanceof Number n ? n.intValue() : null,
                                    trecho(r.getString("enunciado"))));
                        }
                    }
                }
            }
            return new Resumo(tipo, respondidas, acertos, List.copyOf(erros));
        }
    }

    static String trecho(String enunciado) {
        if (enunciado == null) return "";
        String texto = enunciado.replaceAll("\\s+", " ").trim();
        return texto.length() <= LIMITE_TEXTO ? texto : texto.substring(0, LIMITE_TEXTO) + "...";
    }
}
