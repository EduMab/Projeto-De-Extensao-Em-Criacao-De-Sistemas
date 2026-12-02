package br.com.evoluamais.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DicaServiceTest {
    private static final ObjectMapper M = new ObjectMapper();

    static JsonNode questao(int id, String correta) throws Exception {
        return M.readTree("""
                {"idQuestao":%d,"numeroOriginal":7,"prova":"ETEC","edicao":"2024-1",
                 "enunciado":"Qual é o resultado de 3 x 4?","conteudo":{"textoApoio":"Leia com atenção."},
                 "gabarito":"C","alternativas":[
                   {"letra":"A","texto":"7"},{"letra":"B","texto":"10"},{"letra":"C","texto":"%s"},
                   {"letra":"D","texto":"Alternativa"},{"letra":"E","texto":"34"}]}
                """.formatted(id, correta));
    }

    @Test void promptTrazContextoEGabaritoSoParaOrientar() throws Exception {
        String p = DicaService.prompt(questao(1, "12"), false);
        assertTrue(p.contains("questão 7"));
        assertTrue(p.contains("Leia com atenção."));
        assertTrue(p.contains("A) 7"));
        assertFalse(p.contains("D) Alternativa"), "alternativa sem texto útil fica fora");
        assertTrue(p.contains("nunca a revele): C — 12"));
        assertFalse(p.contains("ATENÇÃO"));
        assertTrue(DicaService.prompt(questao(1, "12"), true).contains("ATENÇÃO"));
    }

    @Test void filtroDetectaRespostaRevelada() throws Exception {
        JsonNode q = questao(1, "12");
        assertTrue(DicaService.revela("A alternativa correta é a C.", q));
        assertTrue(DicaService.revela("Fique com a letra (B).", q));
        assertTrue(DicaService.revela("Olhe a opção D com carinho.", q));
        assertTrue(DicaService.revela("Compare (A) e (E).", q));
        assertTrue(DicaService.revela("Multiplicando, você chega em 12.", q));
        assertFalse(DicaService.revela("Pense na tabuada do 3 e some 3 quatro vezes.", q));
        assertFalse(DicaService.revela("Releia a pergunta: as alternativas pedem um produto.", q));
        assertFalse(DicaService.revela("Use 120 minutos como referência.", q), "número maior não é a resposta");

        JsonNode longa = questao(2, "numeral, preposição e verbo");
        assertTrue(DicaService.revela("A resposta envolve Numeral, preposição e verbo.", longa));
        assertFalse(DicaService.revela("Pense na função de cada palavra na frase.", longa));
    }

    @Test void tentaDeNovoQuandoRevelaEGuardaEmCache() throws Exception {
        List<String> prompts = new ArrayList<>();
        var respostas = new ArrayList<>(List.of("É a alternativa C.", "Pense em somas repetidas."));
        var dicas = new DicaService(p -> { prompts.add(p); return respostas.remove(0); });
        assertEquals("Pense em somas repetidas.", dicas.gerar(questao(5, "12")));
        assertEquals(2, prompts.size());
        assertTrue(prompts.get(1).contains("ATENÇÃO"));
        assertEquals("Pense em somas repetidas.", dicas.emCache(5));
        assertEquals("Pense em somas repetidas.", dicas.gerar(questao(5, "12")));
        assertEquals(2, prompts.size(), "segunda chamada usa o cache");
    }

    @Test void devolveNullQuandoIaFalhaOuInsiste() throws Exception {
        assertNull(new DicaService(p -> null).gerar(questao(1, "12")));
        assertNull(new DicaService(p -> "Marque a letra C.").gerar(questao(1, "12")));
        assertNull(new DicaService(p -> "   ").gerar(questao(1, "12")));
        var dicas = new DicaService(p -> "Marque a letra C.");
        dicas.gerar(questao(9, "12"));
        assertNull(dicas.emCache(9));
    }

    @Test void limitaTamanho() throws Exception {
        String grande = "Pense na operação. ".repeat(200);
        String dica = new DicaService(p -> grande).gerar(questao(1, "12"));
        assertTrue(dica.length() <= DicaService.LIMITE_DICA + 1);
        assertTrue(dica.endsWith("…"));
    }

    static JsonNode certoErrado(String gabarito) throws Exception {
        return M.readTree("""
                {"idQuestao":30,"numeroOriginal":null,"prova":"INSS","edicao":"2022",
                 "enunciado":"São equivalentes às emendas constitucionais os tratados internacionais...",
                 "conteudo":{"numeroOriginal":23,"formato":"CERTO_ERRADO"},"gabarito":"%s",
                 "alternativas":[{"letra":"C","texto":"Certo"},{"letra":"E","texto":"Errado"}]}
                """.formatted(gabarito));
    }

    @Test void promptPedeAsTresPartesComExemploResolvido() throws Exception {
        String p = DicaService.prompt(questao(1, "12"), false);
        assertTrue(p.contains("O que a questão pede:"));
        assertTrue(p.contains("Exemplo parecido:"));
        assertTrue(p.contains("Agora é com você:"));
        assertTrue(p.contains("O resultado do exemplo não pode ser igual"));
        assertFalse(p.contains("Certo/Errado"));
    }

    @Test void certoErradoUsaNumeroDoConteudoEBloqueiaJulgamento() throws Exception {
        JsonNode q = certoErrado("C");
        assertTrue(DicaService.certoErrado(q));
        String p = DicaService.prompt(q, false);
        assertTrue(p.contains("questão 23"));
        assertTrue(p.contains("Como é Certo/Errado"));
        assertTrue(DicaService.revela("Essa afirmação está correta, confira o artigo.", q));
        assertTrue(DicaService.revela("O item é falso porque falta um turno.", q));
        assertTrue(DicaService.revela("A resposta é certo.", q));
        assertTrue(DicaService.revela("Marque errado.", q));
        assertFalse(DicaService.revela("Separe as peças: onde se vota, quantos turnos e qual fração. "
                + "Basta uma peça diferente para a afirmação não valer.", q));
        assertFalse(DicaService.revela("Essa afirmação está correta.", questao(1, "12")),
                "fora de Certo/Errado a frase não é julgamento do gabarito");
    }

    @Test void colocaATrechoDaQuestaoPrimeiroSemCortarNada() {
        String pagina = "Questão 02 Leia o cartaz para responder às questões. " + "Texto da questão dois. ".repeat(5)
                + "Questão 03 Suponha que não ocorra o desperdício. (A) 8. (B) 6.";
        String ordenado = DicaService.ordenarTrecho(pagina, 3);
        assertTrue(ordenado.startsWith("Questão 03 Suponha"));
        assertTrue(ordenado.contains("[Trecho anterior da mesma página, só como contexto]"));
        assertTrue(ordenado.contains("Questão 02 Leia o cartaz"));
        assertEquals(pagina, DicaService.ordenarTrecho(pagina, 9), "sem marcador, mantém o texto");
        assertEquals(pagina, DicaService.ordenarTrecho(pagina, 2), "já começa na questão");
        assertEquals("Questão 13 ok", DicaService.ordenarTrecho("Questão 13 ok", 1), "não confunde 13 com 1");
    }

    @Test void limpaMarkdownEPrefixo() {
        assertEquals("O que a questão pede: dividir.\nExemplo parecido:\n- 10 ÷ 2 = 5",
                DicaService.limpar("Dica: **O que a questão pede:** dividir.\n\n\n## Exemplo parecido:\n* 10 ÷ 2 = 5"));
    }
}
