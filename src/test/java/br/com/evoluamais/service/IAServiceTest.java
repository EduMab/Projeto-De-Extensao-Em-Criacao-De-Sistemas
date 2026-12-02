package br.com.evoluamais.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class IAServiceTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test void corpoEhJsonValidoComQuebrasDeLinhaEAspas() throws Exception {
        var ia = new IAService("chave", null);
        String pergunta = "Linha 1\nAs palavras \"sete\" e \\ barra\n\tfim";
        var corpo = mapper.readTree(ia.corpoRequisicao(pergunta));
        assertEquals("openrouter/free", corpo.get("model").asText());
        assertEquals("user", corpo.at("/messages/0/role").asText());
        assertEquals(pergunta, corpo.at("/messages/0/content").asText());
    }

    @Test void modeloPodeSerConfigurado() throws Exception {
        var corpo = mapper.readTree(new IAService("chave", " outro/modelo ").corpoRequisicao("oi"));
        assertEquals("outro/modelo", corpo.get("model").asText());
    }

    @Test void extraiConteudoOuDevolveNull() {
        var ia = new IAService("chave", null);
        assertEquals("Estude frações.", ia.extrairConteudo("{\"choices\":[{\"message\":{\"content\":\" Estude frações. \"}}]}"));
        assertNull(ia.extrairConteudo("{\"choices\":[]}"));
        assertNull(ia.extrairConteudo("{\"choices\":[{\"message\":{\"content\":\"  \"}}]}"));
        assertNull(ia.extrairConteudo("não é json"));
        assertNull(ia.extrairConteudo(null));
    }

    @Test void normalizaEspacosExternosSemAlterarToken() {
        assertEquals("token-de-teste", IAService.normalizarChave(" \t token-de-teste\r\n"));
        assertTrue(new IAService(" token-de-teste\n", null).configurada());
    }

    @Test void rejeitaChaveInvalidaSemConsultarNemRegistrarSegredo() {
        var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(IAService.class);
        var appender = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            for (String chave : new String[]{"token\nprivado", "token privado", "\"token-privado\"", "token\tprivado", "token–privado"}) {
                var ia = new IAService(chave, null);
                assertFalse(ia.configurada());
                assertNull(ia.analisar("pergunta"));
                assertNull(IAService.normalizarChave(chave));
            }
            assertTrue(appender.list.stream().noneMatch(e -> e.getFormattedMessage().contains("token")));
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @Test void semChaveNaoConsulta() {
        var ia = new IAService(" ", null);
        assertFalse(ia.configurada());
        assertNull(ia.analisar("pergunta"));
    }
}
