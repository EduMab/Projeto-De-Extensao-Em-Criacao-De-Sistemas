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
    static final int LIMITE_DICA = 1800;
    private static final int MAX_CACHE = 3000;

    /** Palavra de alternativa seguida de uma letra maiuscula: "alternativa C", "letra (B)". */
    private static final Pattern LETRA_CITADA = Pattern.compile(
            "(?iuU:\\b(?:alternativas?|letras?|op[çc](?:ão|oes|ões|ao)|respostas?|itens?|item|gabarito)\\b)"
                    + "(?:\\s+(?iuU:correta|certa|certo|correto))?(?:\\s+(?iuU:é|e|seria|será))?(?:\\s+(?iuU:a|o))?"
                    + "\\s*[:\\-–]?\\s*\\(?([A-E])\\)?(?![\\p{L}\\p{N}])");
    /** Letra isolada entre parenteses, como aparece nas provas: "(C)". */
    private static final Pattern LETRA_PARENTESES = Pattern.compile("\\(\\s*[A-E]\\s*\\)");
    /** Em Certo/Errado, frases que julgam a afirmacao: "a afirmacao esta errada". */
    private static final Pattern JULGAMENTO = Pattern.compile(
            "(?iuU)\\b(?:afirma[çc](?:ão|ao|ões|oes)|assertiva|item|proposi[çc](?:ão|ao)|frase|enunciado|ela|isso)\\b"
                    + "[^.!?\\n]{0,40}?\\b(?:est[áa]|é|seria|fica|parece)\\s+(?:totalmente\\s+|mesmo\\s+)?"
                    + "(?:cert[ao]|corret[ao]|errad[ao]|incorret[ao]|verdadeir[ao]|fals[ao]|v[áa]lid[ao]|inv[áa]lid[ao])\\b");
    private static final Pattern RESPOSTA_CERTO_ERRADO = Pattern.compile(
            "(?iuU)\\b(?:resposta|gabarito|marque|assinale|julgue)\\b[^.!?\\n]{0,15}\\b(?:certo|errado|verdadeiro|falso)\\b");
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

        dica = limpar(dica);
        if (dica.length() > LIMITE_DICA) dica = dica.substring(0, LIMITE_DICA).trim() + "…";
        if (id > 0) cache.put(id, dica);
        return dica;
    }

    static int numero(JsonNode q) {
        for (JsonNode n : new JsonNode[]{q.path("numeroOriginal"), q.path("conteudo").path("numeroOriginal"), q.path("numero")}) {
            if (n.canConvertToInt() && n.asInt() > 0) return n.asInt();
        }
        return 0;
    }

    static boolean certoErrado(JsonNode q) {
        if ("CERTO_ERRADO".equalsIgnoreCase(q.path("conteudo").path("formato").asText())) return true;
        int certoOuErrado = 0, total = 0;
        for (JsonNode a : q.path("alternativas")) {
            total++;
            if (a.path("texto").asText("").trim().matches("(?iu)certo|errado")) certoOuErrado++;
        }
        return total == 2 && certoOuErrado == 2;
    }

    /**
     * O texto das provas em duas colunas mistura questoes vizinhas. Sem cortar nada,
     * coloca primeiro o trecho que comeca em "Questao N", para a IA nao confundir.
     */
    static String ordenarTrecho(String enunciado, int numero) {
        if (numero <= 0) return enunciado;
        var m = Pattern.compile("(?iuU)\\bquest[ãa]o\\s*0*" + numero + "(?!\\d)").matcher(enunciado);
        if (!m.find() || m.start() == 0) return enunciado;
        String antes = enunciado.substring(0, m.start()).trim();
        if (antes.length() < 80) return enunciado;
        return enunciado.substring(m.start()).trim()
                + "\n\n[Trecho anterior da mesma página, só como contexto]\n" + antes;
    }

    static String prompt(JsonNode q, boolean reforco) {
        int numero = numero(q);
        boolean ce = certoErrado(q);
        String enunciado = ordenarTrecho(q.path("enunciado").asText(""), numero);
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
        if (ce) p.append("Formato: o estudante julga a afirmação como Certo ou Errado.\n");
        if (!apoio.isEmpty()) p.append("\nTexto de apoio:\n").append(apoio).append('\n');
        p.append("\nTexto extraído da prova (o PDF tem colunas e pode misturar outras questões; ")
                .append("considere somente a questão ").append(numero).append("):\n")
                .append(enunciado).append('\n');
        if (alternativas.length() > 0) p.append("\nAlternativas:\n").append(alternativas);
        p.append("\nResposta correta, SOMENTE para você orientar a dica (nunca a revele): ")
                .append(q.path("gabarito").asText("?"));
        if (textoCorreto != null) p.append(" — ").append(textoCorreto);
        p.append("""


                Escreva a dica em texto simples, sem markdown (sem asteriscos, # ou tabelas),
                com até 170 palavras, exatamente nestas partes, cada uma começando numa linha:
                O que a questão pede: 1 ou 2 frases dizendo o conceito ou a habilidade necessária.
                Exemplo parecido: um exemplo inventado e RESOLVIDO, passo a passo (1), 2), 3)),
                que use o mesmo raciocínio da questão em outra situação.
                Agora é com você: o primeiro passo para aplicar esse raciocínio na questão real,
                sem fazer a conta final e sem concluir.

                Como montar o exemplo, conforme o tipo de questão:
                - Conta (divisão, porcentagem, regra de três, geometria...): mesma operação com
                  números diferentes e mais simples. O resultado do exemplo não pode ser igual
                  a nenhuma alternativa.
                - Interpretação de texto: uma frase ou mini texto inventado, mostrando onde
                  está a ideia principal ou a pista que responde.
                - Gramática ou conceito: outras palavras ou outra situação, mostrando o teste
                  que identifica a resposta (você pode incluir uma linha "Testes rápidos:").
                - Figura, gráfico ou tabela que não aparece no texto: como ler esse tipo de
                  imagem, com um exemplo inventado.

                Regras:
                - Não diga qual alternativa é a correta, não cite letras de alternativas e
                  não elimine alternativas.
                - Não repita o texto nem o valor da resposta correta.
                - Não use os mesmos números ou palavras da questão no exemplo.
                - Use linguagem simples, em português, falando diretamente com o estudante.
                """);
        if (ce) {
            p.append("""
                    - Como é Certo/Errado: não diga se a afirmação é certa, errada, verdadeira
                      ou falsa, nem em outras palavras. Ensine a conferir cada detalhe dela.
                    """);
        }
        if (reforco) {
            p.append("\nATENÇÃO: uma dica anterior entregou a resposta. Seja mais indireto, ")
                    .append("não mencione alternativas, o resultado nem se a afirmação vale.\n");
        }
        return p.toString();
    }

    /** Remove marcacao markdown e prefixos que a IA as vezes acrescenta. */
    static String limpar(String dica) {
        String texto = dica.replace("**", "").replace("__", "")
                .replaceAll("(?m)^\\s*#+\\s*", "")
                .replaceAll("(?m)^\\s*[*•]\\s+", "- ")
                .replaceAll("(?iu)^\\s*dica\\s*:\\s*", "")
                .replaceAll("\\n\\s*\\n+", "\n");
        return texto.trim();
    }

    static boolean revela(String dica, JsonNode q) {
        if (LETRA_CITADA.matcher(dica).find() || LETRA_PARENTESES.matcher(dica).find()) return true;
        if (certoErrado(q) && (JULGAMENTO.matcher(dica).find() || RESPOSTA_CERTO_ERRADO.matcher(dica).find())) return true;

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
