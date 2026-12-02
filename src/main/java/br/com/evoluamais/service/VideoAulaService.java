package br.com.evoluamais.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Transforma temas de estudo em videoaulas do YouTube.
 *
 * Com a variavel YOUTUBE_API_KEY, busca o video mais relevante de cada tema na
 * YouTube Data API (SafeSearch estrito, em portugues). Sem a chave, ou se a
 * API falhar, devolve um link de busca no YouTube, que sempre funciona.
 * Os links nunca vem da IA, para nao exibir enderecos inventados.
 */
public class VideoAulaService {

    private static final Logger log = LoggerFactory.getLogger(VideoAulaService.class);
    private static final Pattern ID_VIDEO = Pattern.compile("[A-Za-z0-9_-]{11}");
    private static final Duration VALIDADE_CACHE = Duration.ofHours(24);
    private static final int MAX_CACHE = 2000;
    private static final HttpClient CLIENTE = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public record Video(String tema, String url, String titulo, String canal, String miniatura) {
        /** true quando e um video especifico; false quando e um link de busca. */
        public boolean encontrado() { return titulo != null; }
    }

    private record Guardado(Video video, Instant em) {}

    private final String chave;
    private final Function<URI, String> buscarJson;
    private final Clock clock;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, Guardado> cache = Collections.synchronizedMap(
            new LinkedHashMap<>(128, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, Guardado> mais) {
                    return size() > MAX_CACHE;
                }
            });

    public VideoAulaService() {
        this(System.getenv("YOUTUBE_API_KEY"), VideoAulaService::get, Clock.systemUTC());
    }

    VideoAulaService(String chave, Function<URI, String> buscarJson, Clock clock) {
        this.chave = chave == null || chave.isBlank() ? null : chave.trim();
        this.buscarJson = buscarJson;
        this.clock = clock;
    }

    public List<Video> buscar(List<String> temas) {
        List<Video> videos = new ArrayList<>();
        for (String tema : temas) videos.add(buscar(tema));
        return videos;
    }

    Video buscar(String tema) {
        String chaveCache = tema.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        Instant agora = clock.instant();
        Guardado guardado = cache.get(chaveCache);
        if (guardado != null && agora.isBefore(guardado.em().plus(VALIDADE_CACHE))) return guardado.video();

        Video video = chave == null ? null : pelaApi(tema);
        if (video == null) video = linkDeBusca(tema);
        // Links de busca de falhas da API nao ficam em cache, para tentar de novo depois.
        if (video.encontrado() || chave == null) cache.put(chaveCache, new Guardado(video, agora));
        return video;
    }

    static String consulta(String tema) {
        return tema + " aula";
    }

    static Video linkDeBusca(String tema) {
        String url = "https://www.youtube.com/results?search_query="
                + URLEncoder.encode(consulta(tema), StandardCharsets.UTF_8);
        return new Video(tema, url, null, null, null);
    }

    URI uriDaApi(String tema) {
        return URI.create("https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&maxResults=1"
                + "&safeSearch=strict&relevanceLanguage=pt&regionCode=BR&videoEmbeddable=true"
                + "&q=" + URLEncoder.encode(consulta(tema), StandardCharsets.UTF_8)
                + "&key=" + URLEncoder.encode(chave, StandardCharsets.UTF_8));
    }

    private Video pelaApi(String tema) {
        try {
            String corpo = buscarJson.apply(uriDaApi(tema));
            return corpo == null ? null : ler(tema, mapper.readTree(corpo));
        } catch (Exception e) {
            // Nunca registra a URL: ela contem a chave da API.
            log.warn("Busca de videoaula falhou: {}", e.getClass().getSimpleName());
            return null;
        }
    }

    static Video ler(String tema, JsonNode resposta) {
        for (JsonNode item : resposta.path("items")) {
            String id = item.path("id").path("videoId").asText("");
            if (!ID_VIDEO.matcher(id).matches()) continue;
            JsonNode snippet = item.path("snippet");
            String titulo = desescapar(snippet.path("title").asText("")).trim();
            if (titulo.isEmpty()) continue;
            String miniatura = snippet.path("thumbnails").path("medium").path("url").asText("");
            if (!miniatura.startsWith("https://i.ytimg.com/")) miniatura = null;
            String canal = desescapar(snippet.path("channelTitle").asText("")).trim();
            return new Video(tema, "https://www.youtube.com/watch?v=" + id, titulo,
                    canal.isEmpty() ? null : canal, miniatura);
        }
        return null;
    }

    /** A API devolve titulos com entidades HTML (&quot;, &#39;). */
    static String desescapar(String texto) {
        return texto.replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<")
                .replace("&gt;", ">").replace("&amp;", "&");
    }

    private static String get(URI uri) {
        try {
            HttpResponse<String> resposta = CLIENTE.send(
                    HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(8)).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            if (resposta.statusCode() != 200) {
                log.warn("YouTube Data API respondeu {}", resposta.statusCode());
                return null;
            }
            return resposta.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            log.warn("YouTube Data API indisponivel: {}", e.getClass().getSimpleName());
            return null;
        }
    }
}
