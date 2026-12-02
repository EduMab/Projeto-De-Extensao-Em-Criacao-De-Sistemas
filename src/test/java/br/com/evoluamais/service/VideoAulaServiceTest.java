package br.com.evoluamais.service;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class VideoAulaServiceTest {
    private static final String RESPOSTA = """
            {"items":[
              {"id":{"kind":"youtube#channel"},"snippet":{"title":"Canal"}},
              {"id":{"videoId":"abcdefghijk"},"snippet":{"title":"Divis&atilde;o &quot;f&aacute;cil&quot; &amp; r&#39;&aacute;pida",
                "channelTitle":"Prof. A","thumbnails":{"medium":{"url":"https://i.ytimg.com/vi/abcdefghijk/mqdefault.jpg"}}}}]}
            """;

    @Test void semChaveDevolveLinkDeBuscaSemChamarApi() {
        var servico = new VideoAulaService(null, uri -> { throw new AssertionError("não deveria chamar a API"); }, Clock.systemUTC());
        var v = servico.buscar(List.of("divisão com potências")).get(0);
        assertFalse(v.encontrado());
        assertEquals("https://www.youtube.com/results?search_query=divis%C3%A3o+com+pot%C3%AAncias+aula", v.url());
    }

    @Test void comChaveBuscaVideoSeguroEmPortugues() {
        var uri = new AtomicReference<URI>();
        var servico = new VideoAulaService("CHAVE", u -> { uri.set(u); return RESPOSTA; }, Clock.systemUTC());
        var v = servico.buscar("divisão");
        assertTrue(v.encontrado());
        assertEquals("https://www.youtube.com/watch?v=abcdefghijk", v.url());
        assertEquals("Divis&atilde;o \"f&aacute;cil\" & r'&aacute;pida", v.titulo(), "só as entidades comuns são trocadas");
        assertEquals("Prof. A", v.canal());
        assertEquals("https://i.ytimg.com/vi/abcdefghijk/mqdefault.jpg", v.miniatura());
        String q = uri.get().toString();
        assertTrue(q.startsWith("https://www.googleapis.com/youtube/v3/search?"));
        assertTrue(q.contains("safeSearch=strict") && q.contains("relevanceLanguage=pt") && q.contains("type=video"));
        assertTrue(q.contains("q=divis%C3%A3o+aula") && q.contains("key=CHAVE"));
    }

    @Test void respostaInvalidaOuFalhaViraLinkDeBuscaETentaDeNovo() {
        List<String> respostas = new ArrayList<>(List.of("{\"items\":[{\"id\":{\"videoId\":\"curto\"},\"snippet\":{\"title\":\"x\"}}]}", "não é json"));
        var chamadas = new int[1];
        var servico = new VideoAulaService("CHAVE", u -> { chamadas[0]++; return respostas.isEmpty() ? null : respostas.remove(0); }, Clock.systemUTC());
        assertFalse(servico.buscar("ondas").encontrado());
        assertFalse(servico.buscar("ondas").encontrado());
        assertFalse(servico.buscar("ondas").encontrado());
        assertEquals(3, chamadas[0], "falhas não ficam em cache");
        var semMiniatura = VideoAulaService.ler("x", new com.fasterxml.jackson.databind.ObjectMapper().createObjectNode());
        assertNull(semMiniatura);
    }

    @Test void guardaVideoPor24Horas() {
        var agora = new AtomicReference<>(Instant.parse("2026-12-01T12:00:00Z"));
        var relogio = new Clock() {
            @Override public ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return agora.get(); }
        };
        var chamadas = new int[1];
        var servico = new VideoAulaService("CHAVE", u -> { chamadas[0]++; return RESPOSTA; }, relogio);
        servico.buscar("Divisão");
        servico.buscar("  divisão ");
        assertEquals(1, chamadas[0]);
        agora.set(agora.get().plus(Duration.ofHours(25)));
        servico.buscar("divisão");
        assertEquals(2, chamadas[0]);
    }

    @Test void miniaturaDeOutroDominioEDescartada() throws Exception {
        var json = new com.fasterxml.jackson.databind.ObjectMapper().readTree("""
                {"items":[{"id":{"videoId":"abcdefghijk"},"snippet":{"title":"T","thumbnails":{"medium":{"url":"http://evil.example/x.jpg"}}}}]}""");
        var v = VideoAulaService.ler("t", json);
        assertNull(v.miniatura());
        assertNull(v.canal());
    }
}
