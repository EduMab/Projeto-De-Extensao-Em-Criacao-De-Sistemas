package br.com.evoluamais.service;

import br.com.evoluamais.repository.SimuladoDiarioRepository.QuestaoCorrigida;
import br.com.evoluamais.repository.SimuladoDiarioRepository.SimuladoCorrigido;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RecomendacaoSimuladoServiceTest {
    private static final ObjectMapper M = new ObjectMapper();

    static JsonNode questao(int numero, String enunciado) throws Exception {
        return M.createObjectNode().put("idQuestao", numero).put("numeroOriginal", numero)
                .put("prova", "ETEC").put("edicao", "2017-1").put("enunciado", enunciado).put("gabarito", "C");
    }

    static SimuladoCorrigido simulado(long id, int erros) throws Exception {
        List<QuestaoCorrigida> qs = new ArrayList<>();
        for (int i = 1; i <= 40; i++) {
            boolean acertou = i > erros;
            String materia = i % 2 == 0 ? "Matemática" : "Conhecimentos gerais";
            qs.add(new QuestaoCorrigida(i, questao(i, "Questão " + i + " Calcule a divisão de 1,3 bilhão por 800 milhões."),
                    materia, acertou, acertou ? "C" : (i == 1 ? null : "B")));
        }
        return new SimuladoCorrigido(id, "ETEC", 40 - erros, qs);
    }

    @Test void promptListaErrosComMateriaLetraEPlano() throws Exception {
        String p = RecomendacaoSimuladoService.prompt(simulado(1, 3));
        assertTrue(p.contains("acertou 37 de 40"));
        assertTrue(p.contains("- Matemática: 19 / 1"), "só matérias cadastradas entram na contagem");
        assertFalse(p.contains("Conhecimentos gerais:"));
        assertTrue(p.contains("[Questão 1 do simulado — ETEC 2017-1, nº 1 da prova; marcou nada, correta C]"));
        assertTrue(p.contains("[Questão 2 do simulado — ETEC 2017-1, nº 2 da prova, matéria: Matemática; marcou B, correta C]"));
        assertFalse(p.contains("[Questão 4 do simulado"), "acertos não entram na lista");
        assertTrue(p.contains("Onde você teve mais dificuldade:"));
        assertTrue(p.contains("Plano para esta semana:"));
        assertTrue(p.contains("Antes do próximo simulado:"));
    }

    @Test void limitaQuantidadeDeErrosNoPrompt() throws Exception {
        String p = RecomendacaoSimuladoService.prompt(simulado(1, 40));
        assertTrue(p.contains("(as primeiras 25 de 40)"));
        assertTrue(p.contains("[Questão 25 do simulado"));
        assertFalse(p.contains("[Questão 26 do simulado"));
    }

    @Test void geraLimpaSalvaNoHistoricoEUsaCache() throws Exception {
        List<String> prompts = new ArrayList<>(), salvos = new ArrayList<>();
        var servico = new RecomendacaoSimuladoService(p -> { prompts.add(p); return "**Onde você teve mais dificuldade:**\n* Matemática — divisão"; },
                (estudante, texto) -> salvos.add(estudante + ":" + texto));
        String texto = servico.gerar(7, simulado(10, 2));
        assertEquals("Onde você teve mais dificuldade:\n- Matemática — divisão", texto);
        assertEquals(List.of("7:" + texto), salvos);
        assertEquals(texto, servico.gerar(7, simulado(10, 2)));
        assertEquals(1, prompts.size(), "segunda chamada vem do cache");
        assertEquals(texto, servico.emCache(10));
    }

    @Test void semErrosNaoChamaAIa() throws Exception {
        var servico = new RecomendacaoSimuladoService(p -> { throw new AssertionError("não deveria chamar a IA"); },
                (e, t) -> { throw new AssertionError("não deveria salvar"); });
        assertEquals(RecomendacaoSimuladoService.SEM_ERROS, servico.gerar(1, simulado(3, 0)));
    }

    @Test void falhaDaIaDevolveNullEFalhaDoHistoricoNaoImpede() throws Exception {
        assertNull(new RecomendacaoSimuladoService(p -> null, (e, t) -> {}).gerar(1, simulado(4, 1)));
        var servico = new RecomendacaoSimuladoService(p -> "Plano para esta semana:\n1) Revise divisão.",
                (e, t) -> { throw new IllegalStateException("banco fora"); });
        assertEquals("Plano para esta semana:\n1) Revise divisão.", servico.gerar(1, simulado(5, 1)));
    }

    @Test void materiaGenericaNaoContaComoCadastrada() {
        assertNull(RecomendacaoSimuladoService.materiaCadastrada("Conhecimentos gerais"));
        assertNull(RecomendacaoSimuladoService.materiaCadastrada(" "));
        assertNull(RecomendacaoSimuladoService.materiaCadastrada(null));
        assertEquals("Linguagens", RecomendacaoSimuladoService.materiaCadastrada(" Linguagens "));
    }
}
