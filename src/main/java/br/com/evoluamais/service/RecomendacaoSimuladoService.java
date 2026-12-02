package br.com.evoluamais.service;

import br.com.evoluamais.repository.SimuladoDiarioRepository.QuestaoCorrigida;
import br.com.evoluamais.repository.SimuladoDiarioRepository.SimuladoCorrigido;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Recomendacao de estudo gerada apos o simulado semanal: a IA agrupa os erros
 * por materia e assunto e monta um plano para a semana seguinte.
 *
 * Cada simulado gera a recomendacao uma vez; ela fica em memoria e tambem vai
 * para o historico de recomendacoes do estudante (tabela recomendacao_ia).
 */
public class RecomendacaoSimuladoService {

    static final int MAX_ERROS_NO_PROMPT = 25;
    static final int LIMITE_TRECHO = 700;
    static final int LIMITE_TEXTO = 3000;
    private static final int MAX_CACHE = 2000;
    static final String SEM_ERROS = """
            Parabéns: você acertou todas as questões deste simulado!
            Para a próxima semana:
            1) Mantenha o ritmo resolvendo questões de provas anteriores.
            2) Treine o tempo: tente fazer 10 questões em 30 minutos.
            3) Revise os assuntos que você sentiu mais demorados, mesmo tendo acertado.""";

    private final Function<String, String> ia;
    private final BiConsumer<Integer, String> historico;
    private final Map<Long, String> cache = Collections.synchronizedMap(
            new LinkedHashMap<>(128, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<Long, String> mais) {
                    return size() > MAX_CACHE;
                }
            });

    public RecomendacaoSimuladoService() {
        this(new IAService()::analisar, new RecomendacaoIAService()::salvarRecomendacao);
    }

    public RecomendacaoSimuladoService(Function<String, String> ia, BiConsumer<Integer, String> historico) {
        this.ia = ia;
        this.historico = historico;
    }

    public String emCache(long idSimulado) {
        return cache.get(idSimulado);
    }

    /** Devolve a recomendacao, ou null quando a IA nao responde. */
    public String gerar(int estudante, SimuladoCorrigido simulado) {
        String pronta = cache.get(simulado.id());
        if (pronta != null) return pronta;

        String texto;
        if (simulado.questoes().stream().allMatch(QuestaoCorrigida::acertou)) {
            texto = SEM_ERROS;
        } else {
            String resposta = ia.apply(prompt(simulado));
            if (resposta == null || resposta.isBlank()) return null;
            texto = DicaService.limpar(resposta);
            if (texto.length() > LIMITE_TEXTO) texto = texto.substring(0, LIMITE_TEXTO).trim() + "…";
            try {
                historico.accept(estudante, texto);
            } catch (RuntimeException e) {
                LoggerFactory.getLogger(RecomendacaoSimuladoService.class)
                        .warn("Recomendacao nao salva no historico: {}", e.getClass().getSimpleName());
            }
        }
        cache.put(simulado.id(), texto);
        return texto;
    }

    static String materiaCadastrada(String materia) {
        if (materia == null || materia.isBlank()) return null;
        String m = materia.trim();
        return m.equalsIgnoreCase("Conhecimentos gerais") || m.equalsIgnoreCase("Geral") ? null : m;
    }

    static String prompt(SimuladoCorrigido s) {
        List<QuestaoCorrigida> erros = s.questoes().stream().filter(q -> !q.acertou()).toList();

        // Acertos e erros por materia cadastrada, quando a prova informa a materia (ENEM, por exemplo).
        Map<String, int[]> porMateria = new TreeMap<>();
        for (QuestaoCorrigida q : s.questoes()) {
            String materia = materiaCadastrada(q.materia());
            if (materia == null) continue;
            int[] conta = porMateria.computeIfAbsent(materia, m -> new int[2]);
            conta[q.acertou() ? 0 : 1]++;
        }

        StringBuilder p = new StringBuilder();
        p.append("Você é um professor do aplicativo Evolua+. Um estudante do ensino médio acabou ")
                .append("o simulado semanal ").append(s.tipo()).append(" e acertou ")
                .append(s.acertos()).append(" de ").append(s.questoes().size()).append(" questões.\n");
        if (!porMateria.isEmpty()) {
            p.append("\nDesempenho por matéria cadastrada (acertos / erros):\n");
            porMateria.forEach((m, c) -> p.append("- ").append(m).append(": ")
                    .append(c[0]).append(" / ").append(c[1]).append('\n'));
        }

        p.append("\nQuestões que ele errou");
        if (erros.size() > MAX_ERROS_NO_PROMPT) p.append(" (as primeiras ").append(MAX_ERROS_NO_PROMPT)
                .append(" de ").append(erros.size()).append(")");
        p.append(". O texto foi extraído do PDF e pode misturar questões vizinhas; ")
                .append("considere o trecho que começa em \"Questão N\":\n");
        for (QuestaoCorrigida q : erros.subList(0, Math.min(erros.size(), MAX_ERROS_NO_PROMPT))) {
            JsonNode j = q.questao();
            int numero = DicaService.numero(j);
            String trecho = DicaService.ordenarTrecho(j.path("enunciado").asText(""), numero)
                    .replaceAll("\\s+", " ").trim();
            if (trecho.length() > LIMITE_TRECHO) trecho = trecho.substring(0, LIMITE_TRECHO) + "…";
            p.append("\n[Questão ").append(q.posicao()).append(" do simulado — ")
                    .append(j.path("prova").asText("")).append(' ').append(j.path("edicao").asText(""));
            if (numero > 0) p.append(", nº ").append(numero).append(" da prova");
            String materia = materiaCadastrada(q.materia());
            if (materia != null) p.append(", matéria: ").append(materia);
            p.append("; marcou ").append(q.letraMarcada() == null ? "nada" : q.letraMarcada())
                    .append(", correta ").append(j.path("gabarito").asText("?")).append("]\n")
                    .append(trecho).append('\n');
        }

        p.append("""

                Tarefa:
                1. Para cada questão errada, identifique a matéria (Matemática, Português,
                   Física, Química, Biologia, História, Geografia, Inglês, etc.) e o assunto
                   específico (por exemplo: "porcentagem", "classes gramaticais", "ondas").
                   Quando a matéria cadastrada for informada, use-a.
                2. Agrupe os erros e escolha as 3 a 5 matérias/assuntos com mais erros.
                3. Monte um plano de estudo para os 7 dias até o próximo simulado.

                Responda em texto simples, sem markdown (sem asteriscos, # ou tabelas),
                com até 280 palavras, exatamente nestas partes, cada uma começando numa linha:
                Onde você teve mais dificuldade:
                - Matéria — assuntos (número de erros; questões X, Y do simulado)
                Plano para esta semana:
                1) Dia(s) e tempo sugerido: o que estudar, de que jeito (resumo, exercícios,
                   videoaula, refazer as questões X e Y) e por quê.
                (4 a 6 itens, começando pelo que teve mais erros)
                Antes do próximo simulado:
                1 ou 2 orientações práticas (tempo de prova, leitura do enunciado etc.).

                Seja específico e encorajador, fale diretamente com o estudante, em português.
                Pode citar as questões pelo número do simulado, porque ele já viu a correção.
                """);
        return p.toString();
    }
}
