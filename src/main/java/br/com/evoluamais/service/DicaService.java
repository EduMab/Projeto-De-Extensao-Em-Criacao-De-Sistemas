package br.com.evoluamais.service;

import com.fasterxml.jackson.databind.JsonNode;

import java.text.Normalizer;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Gera dicas para uma questao sem revelar a resposta.
 *
 * A IA recebe o gabarito apenas para orientar a dica. Antes de devolver, o
 * texto passa por um filtro que rejeita mencoes a letras de alternativas e ao
 * texto da alternativa correta. A dica de cada questao fica em memoria e e
 * reaproveitada por todos os estudantes, poupando a cota da API.
 */
public class DicaService {

    static final int LIMITE_ENUNCIADO = 6000;
    static final int LIMITE_DICA = 1200;
    private static final int MAX_CACHE = 3000;

    /** Palavra de alternativa seguida de uma letra maiuscula: "alternativa C", "letra (B)". */
    private static final Pattern LETRA_CITADA = Pattern.compile(
            "(?iu:\\b(?:alternativas?|letras?|op[çc](?:ão|oes|ões|ao)|respostas?|itens?|item|gabarito)\\b)"
                    + "(?:\\s+(?iu:correta|certa|certo|correto))?(?:\\s+(?iu:é|e|seria|será))?(?:\\s+(?iu:a|o))?"
                    + "\\s*[:\\-–]?\\s*\\(?([A-E])\\)?(?![\\p{L}\\p{N}])");
    /** Letra isolada entre parenteses, como aparece nas provas: "(C)". */
    private static final Pattern LETRA_PARENTESES = Pattern.compile("\\(\\s*[A-E]\\s*\\)");
    private static final Pattern TEXTO_GENERICO = Pattern.compile("(?iu)^\\s*(alternativa\\s*)?\\(?[A-E]?\\)?\\s*$");

    private final Function<String, String> ia;
    private final Map<Integer, String> cache = Collections.synchronizedMap(
            new LinkedHashMap<>(256, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<Integer, String> mais) {
                    return size() > MAX_CACHE;
                }
            });

    public DicaService() {
        this(new IAService()::analisar);
    }

    public DicaService(Function<String, String> ia) {
        this.ia = ia;
    }

    public String emCache(int idQuestao) {
        return cache.get(idQuestao);
    }

    /** Devolve a dica, ou null quando a IA falha ou insiste em revelar a resposta. */
    public String gerar(JsonNode questao) {
        int id = questao.path("idQuestao").asInt();
        String pronta = cache.get(id);
        if (pronta != null) return pronta;

        String dica = ia.apply(prompt(questao, false));
        if (dica != null && revela(dica, questao)) {
            dica = ia.apply(prompt(questao, true));
        }
        if (dica == null || dica.isBlank() || revela(dica, questao)) return null;

        dica = dica.trim();
        if (dica.length() > LIMITE_DICA) dica = dica.substring(0, LIMITE_DICA).trim() + "…";
        if (id > 0) cache.put(id, dica);
        return dica;
    }

    static String prompt(JsonNode q, boolean reforco) {
        int numero = q.path("numeroOriginal").asInt();
        String enunciado = q.path("enunciado").asText("");
        if (enunciado.length() > LIMITE_ENUNCIADO) enunciado = enunciado.substring(0, LIMITE_ENUNCIADO) + "…";
        String apoio = q.path("conteudo").path("textoApoio").asText("").trim();

        StringBuilder alternativas = new StringBuilder();
        String textoCorreto = null;
        for (JsonNode a : q.path("alternativas")) {
            String letra = a.path("letra").asText();
            String texto = a.path("texto").asText("").trim();
            boolean util = !TEXTO_GENERICO.matcher(texto).matches();
            if (util) alternativas.append(letra).append(") ").append(texto).append('\n');
            if (letra.equals(q.path("gabarito").asText())) textoCorreto = util ? texto : null;
        }

        StringBuilder p = new StringBuilder();
        p.append("Você é um professor do aplicativo Evolua+ ajudando um estudante do ensino médio ")
                .append("a resolver UMA questão de prova sozinho.\n\n")
                .append("Prova: ").append(q.path("prova").asText("")).append(", edição ")
                .append(q.path("edicao").asText("")).append(", questão ").append(numero).append(".\n");
        if (!apoio.isEmpty()) p.append("\nTexto de apoio:\n").append(apoio).append('\n');
        p.append("\nTexto extraído da prova (pode conter trechos de outras questões da mesma página; ")
                .append("considere somente a questão ").append(numero).append("):\n")
                .append(enunciado).append('\n');
        if (alternativas.length() > 0) p.append("\nAlternativas:\n").append(alternativas);
        p.append("\nAlternativa correta, SOMENTE para você orientar a dica (nunca a revele): ")
                .append(q.path("gabarito").asText("?"));
        if (textoCorreto != null) p.append(" — ").append(textoCorreto);
        p.append("""


                Escreva uma dica curta (2 a 4 frases) que ajude o estudante a raciocinar.
                Regras:
                - Não diga qual alternativa é a correta, nem cite letras de alternativas.
                - Não repita o texto da alternativa correta e não elimine alternativas.
                - Não resolva a conta inteira nem dê o resultado final.
                - Aponte o conceito envolvido, o trecho do texto a observar ou o primeiro passo.
                - Se a questão depender de figura, gráfico ou tabela que não aparece no texto,
                  dê uma estratégia geral para analisar esse tipo de imagem.
                - Use linguagem simples, em português, falando diretamente com o estudante.
                """);
        if (reforco) {
            p.append("\nATENÇÃO: uma dica anterior entregou a resposta. Seja mais indireto ")
                    .append("e não mencione alternativas nem o resultado.\n");
        }
        return p.toString();
    }

    static boolean revela(String dica, JsonNode q) {
        if (LETRA_CITADA.matcher(dica).find() || LETRA_PARENTESES.matcher(dica).find()) return true;

        String gabarito = q.path("gabarito").asText();
        for (JsonNode a : q.path("alternativas")) {
            if (!a.path("letra").asText().equals(gabarito)) continue;
            String texto = normalizar(a.path("texto").asText(""));
            if (TEXTO_GENERICO.matcher(texto).matches()) return false;
            String alvo = normalizar(dica);
            if (texto.length() >= 15 && alvo.contains(texto)) return true;
            // Respostas numericas curtas ("12", "3/4", "25%") so contam como numero inteiro.
            if (texto.matches("[\\d\\s.,/%+\\-]+") && texto.replaceAll("\\D", "").length() >= 2) {
                return Pattern.compile("(?<!\\d)(?<!\\d[.,])" + Pattern.quote(texto) + "(?!\\d)(?![.,]\\d)").matcher(alvo).find();
            }
        }
        return false;
    }

    private static String normalizar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }
}
