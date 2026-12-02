package br.com.evoluamais.controller;

import br.com.evoluamais.repository.SimuladoDiarioRepository;
import br.com.evoluamais.service.DicaService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.time.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SimuladoDiarioDicaControllerTest {
    static class Repo extends SimuladoDiarioRepository {
        int estudante; long id; int posicao;
        @Override public JsonNode questaoParaDica(int estudante, long id, int posicao) {
            this.estudante = estudante; this.id = id; this.posicao = posicao;
            if (id == 404) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Simulado nao encontrado.");
            return new ObjectMapper().createObjectNode().put("idQuestao", posicao).put("gabarito", "C");
        }
    }

    @Test void exigeSessaoOrigemLimitaENaoExpoeGabarito() throws Exception {
        var repo = new Repo();
        var chamadas = new AtomicInteger();
        var dicas = new DicaService(p -> { chamadas.incrementAndGet(); return "Releia o enunciado com calma."; });
        var controller = new SimuladoDiarioController(repo, Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneId.of("America/Sao_Paulo")), dicas);
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();
        var sessao = new MockHttpSession(); sessao.setAttribute("idEstudante", 7);
        String rota = "/api/simulados-semanais/55/questoes/3/dica";

        mvc.perform(post(rota).header("X-Evolua-Request", "simulado")).andExpect(status().isUnauthorized());
        mvc.perform(post(rota).session(sessao)).andExpect(status().isForbidden());
        mvc.perform(post(rota).session(sessao).header("X-Evolua-Request", "simulado"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dica").value("Releia o enunciado com calma."))
                .andExpect(jsonPath("$.gabarito").doesNotExist());
        assertEquals(7, repo.estudante); assertEquals(55, repo.id); assertEquals(3, repo.posicao);

        // Mesma questao: vem do cache, sem esperar o intervalo.
        mvc.perform(post(rota).session(sessao).header("X-Evolua-Request", "simulado")).andExpect(status().isOk());
        assertEquals(1, chamadas.get());
        // Questao nova dentro de 10 s: bloqueada.
        mvc.perform(post("/api/simulados-semanais/55/questoes/4/dica").session(sessao).header("X-Evolua-Request", "simulado"))
                .andExpect(status().isTooManyRequests());
        mvc.perform(post("/api/simulados-semanais/404/questoes/1/dica").session(sessao).header("X-Evolua-Request", "simulado"))
                .andExpect(status().isNotFound());
    }

    @Test void falhaDaIaViraServicoIndisponivel() throws Exception {
        var controller = new SimuladoDiarioController(new Repo(), Clock.systemUTC(), new DicaService(p -> null));
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();
        var sessao = new MockHttpSession(); sessao.setAttribute("idEstudante", 8);
        mvc.perform(post("/api/simulados-semanais/1/questoes/1/dica").session(sessao).header("X-Evolua-Request", "simulado"))
                .andExpect(status().isServiceUnavailable());
    }
}
