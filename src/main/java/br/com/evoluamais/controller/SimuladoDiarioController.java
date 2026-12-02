package br.com.evoluamais.controller;

import br.com.evoluamais.repository.SimuladoDiarioRepository;
import br.com.evoluamais.service.DicaService;
import br.com.evoluamais.service.LimiteRecomendacao;
import br.com.evoluamais.service.RecomendacaoSimuladoService;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.util.*;

@RestController
@RequestMapping({"/api/simulados-semanais", "/api/simulados-diarios"})
public class SimuladoDiarioController {
    private final SimuladoDiarioRepository repository;
    private final Clock clock;
    private final DicaService dicas;
    private final RecomendacaoSimuladoService recomendacoes;
    /** Uma recomendacao nova a cada 30 s por estudante; as ja geradas voltam na hora. */
    private final LimiteRecomendacao limiteRecomendacoes = new LimiteRecomendacao(Duration.ofSeconds(30));
    /** Uma dica nova a cada 10 s por estudante; dicas ja geradas voltam na hora. */
    private final LimiteRecomendacao limiteDicas = new LimiteRecomendacao(Duration.ofSeconds(10));
    @org.springframework.beans.factory.annotation.Autowired
    public SimuladoDiarioController(SimuladoDiarioRepository repository) {
        this(repository, Clock.system(ZoneId.of("America/Sao_Paulo")));
    }
    SimuladoDiarioController(SimuladoDiarioRepository repository, Clock clock) { this(repository, clock, new DicaService()); }
    SimuladoDiarioController(SimuladoDiarioRepository repository, Clock clock, DicaService dicas) {
        this(repository, clock, dicas, new RecomendacaoSimuladoService());
    }
    SimuladoDiarioController(SimuladoDiarioRepository repository, Clock clock, DicaService dicas, RecomendacaoSimuladoService recomendacoes) {
        this.repository = repository; this.clock = clock; this.dicas = dicas; this.recomendacoes = recomendacoes;
    }
    private int estudante(HttpSession session) {
        Object id = session.getAttribute("idEstudante");
        if (!(id instanceof Integer)) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Faca login para acessar seus simulados.");
        return (Integer) id;
    }
    private void origem(String header) {
        if (!"simulado".equals(header)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Requisicao invalida.");
    }
    @GetMapping("/acervo") public Map<String, Object> acervo(@RequestParam(defaultValue="ETEC") String tipo, @RequestParam(defaultValue="INGLES") String idioma) { return repository.acervo(tipo,idioma); }
    // As rotas antigas tambem obedecem ao intervalo semanal.
    @PostMapping({"/atual", "/hoje"}) public Map<String, Object> hoje(HttpSession session, @RequestParam(defaultValue="INGLES") String idioma, @RequestHeader(value="X-Evolua-Request", required=false) String header) {
        int id = estudante(session); origem(header); return repository.iniciar(id, LocalDate.now(clock),idioma);
    }
    @GetMapping("/historico") public List<Map<String, Object>> historico(HttpSession session) { return repository.historico(estudante(session)); }
    @GetMapping("/{id}") public Map<String, Object> obter(@PathVariable long id, HttpSession session) { return repository.obter(estudante(session), id); }
    public record Resposta(int idAlternativa) {}
    @PutMapping("/{id}/questoes/{posicao}/resposta") public Map<String, Boolean> responder(@PathVariable long id, @PathVariable int posicao,
            @RequestBody Resposta resposta, HttpSession session, @RequestHeader(value="X-Evolua-Request", required=false) String header) {
        int estudante = estudante(session); origem(header); repository.responder(estudante, id, posicao, resposta.idAlternativa()); return Map.of("salva", true);
    }
    @PostMapping("/{id}/finalizar") public Map<String, Object> finalizar(@PathVariable long id, HttpSession session,
            @RequestHeader(value="X-Evolua-Request", required=false) String header) {
        int estudante = estudante(session); origem(header); return repository.finalizar(estudante, id);
    }
    @PostMapping("/{id}/questoes/{posicao}/dica") public Map<String, String> dica(@PathVariable long id, @PathVariable int posicao,
            HttpSession session, @RequestHeader(value="X-Evolua-Request", required=false) String header) {
        int estudante = estudante(session); origem(header);
        JsonNode questao = repository.questaoParaDica(estudante, id, posicao);
        String pronta = dicas.emCache(questao.path("idQuestao").asInt());
        if (pronta != null) return Map.of("dica", pronta);
        if (!limiteDicas.permitir(estudante, clock.instant()))
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Aguarde alguns segundos para pedir outra dica.");
        String dica = dicas.gerar(questao);
        if (dica == null)
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Nao foi possivel gerar uma dica agora. Tente novamente em instantes.");
        return Map.of("dica", dica);
    }
    @PostMapping("/{id}/recomendacao") public Map<String, String> recomendacao(@PathVariable long id,
            HttpSession session, @RequestHeader(value="X-Evolua-Request", required=false) String header) {
        int estudante = estudante(session); origem(header);
        String pronta = recomendacoes.emCache(id);
        var simulado = repository.corrigidoParaRecomendacao(estudante, id);
        if (pronta != null) return Map.of("recomendacao", pronta);
        if (!limiteRecomendacoes.permitir(estudante, clock.instant()))
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Aguarde alguns segundos para gerar outra recomendacao.");
        String texto = recomendacoes.gerar(estudante, simulado);
        if (texto == null)
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Nao foi possivel gerar a recomendacao agora. Tente novamente em instantes.");
        return Map.of("recomendacao", texto);
    }
}
