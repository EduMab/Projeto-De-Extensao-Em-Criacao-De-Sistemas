package br.com.evoluamais.controller;

import br.com.evoluamais.repository.SimuladoDiarioRepository;
import br.com.evoluamais.service.DicaService;
import br.com.evoluamais.service.RecomendacaoSimuladoService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.time.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SimuladoDiarioRecomendacaoControllerTest {
    static class Repo extends SimuladoDiarioRepository {
        @Override public SimuladoCorrigido corrigidoParaRecomendacao(int estudante, long id) {
            if (id == 404) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Simulado nao encontrado.");
            if (id == 409) throw new ResponseStatusException(HttpStatus.CONFLICT, "Finalize o simulado para gerar a recomendacao.");
            var q = new ObjectMapper().createObjectNode().put("idQuestao", 1).put("gabarito", "C").put("enunciado", "Calcule.");
            return new SimuladoCorrigido(id, "ETEC", 39, List.of(new QuestaoCorrigida(1, q, null, false, "B")));
        }
    }

    @Test void geraRecomendacaoComSessaoOrigemECache() throws Exception {
        var chamadas = new AtomicInteger();
        var servico = new RecomendacaoSimuladoService(p -> { chamadas.incrementAndGet(); return "Plano para esta semana:\n1) Revise divisão."; }, (e, t) -> {});
        var controller = new SimuladoDiarioController(new Repo(), Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneId.of("America/Sao_Paulo")),
                new DicaService(p -> null), servico);
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();
        var sessao = new MockHttpSession(); sessao.setAttribute("idEstudante", 7);

        mvc.perform(post("/api/simulados-semanais/5/recomendacao").header("X-Evolua-Request", "simulado")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/simulados-semanais/5/recomendacao").session(sessao)).andExpect(status().isForbidden());
        mvc.perform(post("/api/simulados-semanais/5/recomendacao").session(sessao).header("X-Evolua-Request", "simulado"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.recomendacao").value("Plano para esta semana:\n1) Revise divisão."));
        mvc.perform(post("/api/simulados-semanais/5/recomendacao").session(sessao).header("X-Evolua-Request", "simulado")).andExpect(status().isOk());
        assertEquals(1, chamadas.get(), "a segunda vem do cache, sem esperar o intervalo");
        mvc.perform(post("/api/simulados-semanais/6/recomendacao").session(sessao).header("X-Evolua-Request", "simulado"))
                .andExpect(status().isTooManyRequests());
        mvc.perform(post("/api/simulados-semanais/409/recomendacao").session(sessao).header("X-Evolua-Request", "simulado"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/simulados-semanais/404/recomendacao").session(sessao).header("X-Evolua-Request", "simulado"))
                .andExpect(status().isNotFound());
    }

    @Test void falhaDaIaViraServicoIndisponivel() throws Exception {
        var controller = new SimuladoDiarioController(new Repo(), Clock.systemUTC(), new DicaService(p -> null),
                new RecomendacaoSimuladoService(p -> null, (e, t) -> {}));
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();
        var sessao = new MockHttpSession(); sessao.setAttribute("idEstudante", 8);
        mvc.perform(post("/api/simulados-semanais/1/recomendacao").session(sessao).header("X-Evolua-Request", "simulado"))
                .andExpect(status().isServiceUnavailable());
    }
}
