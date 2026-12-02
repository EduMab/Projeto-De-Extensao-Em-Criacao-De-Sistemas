package br.com.evoluamais.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Integracao com a OpenRouter.
 *
 * O corpo da requisicao e montado com Jackson: o prompt tem quebras de linha,
 * aspas e trechos de enunciados, que tornavam invalido o JSON montado com
 * String.formatted().
 */
public class IAService {

    private static final Logger log = LoggerFactory.getLogger(IAService.class);
    private static final URI ENDPOINT = URI.create("https://openrouter.ai/api/v1/chat/completions");
    private static final String MODELO_PADRAO = "openrouter/free";
    private static final HttpClient CLIENTE = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final ObjectMapper mapper = new ObjectMapper();
    private final String apiKey;
    private final String modelo;

    public IAService() {
        this(System.getenv("OPENROUTER_API_KEY"), System.getenv("OPENROUTER_MODEL"));
    }

    IAService(String apiKey, String modelo) {
        this.apiKey = normalizarChave(apiKey);
        this.modelo = modelo == null || modelo.isBlank() ? MODELO_PADRAO : modelo.trim();
        if (!configurada()) {
            log.warn("Variavel OPENROUTER_API_KEY ausente ou com formato invalido; a recomendacao por IA ficara indisponivel.");
        }
    }

    public boolean configurada() {
        return apiKey != null && !apiKey.isBlank();
    }

    /** Envia a pergunta ao modelo e devolve o texto da resposta, ou null em caso de falha. */
    public String analisar(String pergunta) {
        if (!configurada()) {
            log.warn("Consulta a IA ignorada: chave da API nao configurada.");
            return null;
        }
        try {
            HttpRequest requisicao = HttpRequest.newBuilder(ENDPOINT)
                    .timeout(Duration.ofSeconds(60))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .header("X-Title", "Evolua+")
                    .POST(HttpRequest.BodyPublishers.ofString(corpoRequisicao(pergunta)))
                    .build();

            HttpResponse<String> resposta = CLIENTE.send(requisicao, HttpResponse.BodyHandlers.ofString());
            if (resposta.statusCode() != 200) {
                log.warn("OpenRouter respondeu HTTP {}.", resposta.statusCode());
                return null;
            }
            String analise = extrairConteudo(resposta.body());
            if (analise == null) {
                log.warn("Resposta da OpenRouter sem conteudo.");
            }
            return analise;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Consulta a IA interrompida.");
            return null;
        } catch (IllegalArgumentException e) {
            // Excecoes de cabecalho podem incluir a chave; nunca registre a mensagem.
            log.warn("Configuracao invalida na requisicao a OpenRouter.");
            return null;
        } catch (IOException e) {
            log.warn("Falha de comunicacao com a OpenRouter ({}).", e.getClass().getSimpleName());
            return null;
        }
    }

    String corpoRequisicao(String pergunta) throws JsonProcessingException {
        ObjectNode corpo = mapper.createObjectNode();
        corpo.put("model", modelo);
        corpo.putArray("messages").addObject()
                .put("role", "user")
                .put("content", pergunta);
        return mapper.writeValueAsString(corpo);
    }

    String extrairConteudo(String corpo) {
        if (corpo == null || corpo.isBlank()) return null;
        try {
            JsonNode conteudo = mapper.readTree(corpo)
                    .path("choices").path(0).path("message").path("content");
            if (!conteudo.isTextual() || conteudo.asText().isBlank()) return null;
            return conteudo.asText().trim();
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    /** Remove espacos externos de copia/cola e rejeita tokens com caracteres invalidos. */
    static String normalizarChave(String valor) {
        if (valor == null) return null;
        String chave = valor.strip();
        if (chave.isEmpty() || !chave.chars().allMatch(c -> c >= 33 && c <= 126 && c != 34 && c != 39)) return null;
        return chave;
    }

    public String gerarRecomendacao(
            String disciplina,
            double percentualAcerto,
            int questoesRespondidas,
            String errosDetalhados) {

        String erros = errosDetalhados == null || errosDetalhados.isBlank()
                ? "Nenhuma questão errada registrada."
                : errosDetalhados;

        String pergunta = """
                Você é o assistente educacional do aplicativo Evolua+.

                Um estudante está se preparando para uma prova.

                Disciplina que ele quer priorizar: %s
                Questões respondidas: %d
                Percentual de acertos: %.2f%%

                Questões que o estudante errou (podem ser de várias disciplinas;
                os trechos foram extraídos das provas e podem estar incompletos):
                %s

                Analise o desempenho do estudante considerando
                o percentual de acertos e as questões erradas,
                dando destaque à disciplina que ele quer priorizar.

                Identifique os principais pontos que precisam ser
                estudados e forneça uma recomendação curta,
                objetiva e personalizada.

                Não informe a resposta correta das questões.
                Foque apenas em orientar os estudos.

                Responda em português, em texto simples, sem markdown.

                Termine com uma linha "Temas para pesquisar:" seguida de 2 a 4 linhas
                no formato "- tema", com os assuntos que ele deve rever. Cada tema deve
                ter até 6 palavras e servir como busca de videoaula (por exemplo:
                "- divisão com potências de 10", "- classes gramaticais").
                """.formatted(
                disciplina,
                questoesRespondidas,
                percentualAcerto,
                erros
        );

        return analisar(pergunta);
    }

    /** Mantido para compatibilidade com as classes de teste manuais. */
    public String gerarRecomendacao(String disciplina, double percentualAcerto, String errosDetalhados) {
        return gerarRecomendacao(disciplina, percentualAcerto, 0, errosDetalhados);
    }
}
