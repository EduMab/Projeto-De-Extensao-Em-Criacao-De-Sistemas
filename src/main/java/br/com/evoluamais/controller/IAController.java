package br.com.evoluamais.controller;

import br.com.evoluamais.service.DesempenhoService;
import br.com.evoluamais.service.LimiteRecomendacao;
import br.com.evoluamais.service.VideoAulaService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import br.com.evoluamais.model.DesempenhoResumo;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/ia")
public class IAController {

    /** Mesmas opcoes do seletor do painel; o valor vai para o prompt da IA. */
    static final Set<String> DISCIPLINAS = Set.of(
            "Matemática", "Português", "História", "Geografia", "Biologia", "Física", "Química");

    private final DesempenhoService desempenhoService;
    private final VideoAulaService videos;
    /** Compartilhado com /simulado/finalizar, que tambem chama a IA. */
    private static final LimiteRecomendacao LIMITE = new LimiteRecomendacao(Duration.ofSeconds(30));

    /** Valida a disciplina e aplica o intervalo minimo entre chamadas a IA. */
    static void validarPedido(int idEstudante, String disciplina) {
        if (!DISCIPLINAS.contains(disciplina)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escolha uma disciplina da lista.");
        }
        Instant agora = Instant.now();
        if (!LIMITE.permitir(idEstudante, agora)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Aguarde " + Math.max(LIMITE.segundosRestantes(idEstudante, agora), 1)
                            + " segundos para pedir outra recomendação.");
        }
    }

    public IAController() {
        this(new DesempenhoService(), new VideoAulaService());
    }

    IAController(DesempenhoService desempenhoService, VideoAulaService videos) {
        this.desempenhoService = desempenhoService;
        this.videos = videos;
    }

    @GetMapping("/recomendacao/{idEstudante}")
    public String gerarRecomendacao(
            @PathVariable int idEstudante,
            @RequestParam int idProva,
            @RequestParam String disciplina) {

        validarPedido(idEstudante, disciplina);

        return desempenhoService.gerarRecomendacao(
                idEstudante,
                idProva,
                disciplina
        );
    }

    /** Recomendacao do painel com videoaulas do YouTube para os temas apontados pela IA. */
    @GetMapping("/recomendacao/{idEstudante}/completa")
    public Map<String, Object> gerarRecomendacaoCompleta(
            @PathVariable int idEstudante,
            @RequestParam int idProva,
            @RequestParam String disciplina) {

        validarPedido(idEstudante, disciplina);
        var separado = desempenhoService.gerarRecomendacaoComTemas(idEstudante, idProva, disciplina);
        List<Map<String, Object>> lista = videos.buscar(separado.temas()).stream().map(v -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("tema", v.tema()); item.put("url", v.url()); item.put("encontrado", v.encontrado());
            if (v.encontrado()) { item.put("titulo", v.titulo()); item.put("canal", v.canal()); item.put("miniatura", v.miniatura()); }
            return item;
        }).toList();
        Map<String, Object> resposta = new LinkedHashMap<>();
        resposta.put("recomendacao", separado.texto());
        resposta.put("videos", lista);
        return resposta;
    }

    @GetMapping("/desempenho/{idEstudante}")
    public double obterDesempenho(
            @PathVariable int idEstudante) {

        return desempenhoService.obterPercentual(idEstudante);
    }

    @GetMapping("/respostas/{idEstudante}")
    public int obterQuantidadeRespostas(
            @PathVariable int idEstudante) {

        return desempenhoService.obterQuantidadeRespostas(
                idEstudante
        );
    }
    @GetMapping("/acertos/{idEstudante}")
    public int obterQuantidadeAcertos(
            @PathVariable int idEstudante) {

        return desempenhoService.obterQuantidadeAcertos(
                idEstudante
        );
    }
    @GetMapping("/erros/{idEstudante}")
    public int obterQuantidadeErros(
            @PathVariable int idEstudante) {

        return desempenhoService.obterQuantidadeErros(
                idEstudante
        );
    }
    @GetMapping("/resumo/{idEstudante}")
    public DesempenhoResumo obterResumo(
            @PathVariable int idEstudante) {

        return desempenhoService.obterResumo(idEstudante);
    }
}