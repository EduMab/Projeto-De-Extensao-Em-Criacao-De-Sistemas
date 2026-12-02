package br.com.evoluamais.controller;

import br.com.evoluamais.service.DesempenhoService;
import br.com.evoluamais.service.TemasRecomendacao;
import br.com.evoluamais.service.VideoAulaService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class IAControllerVideosTest {
    static class Desempenho extends DesempenhoService {
        @Override public TemasRecomendacao.Separado gerarRecomendacaoComTemas(int idEstudante, int idProva, String disciplina) {
            return new TemasRecomendacao.Separado("Revise divisão.", List.of("divisão"));
        }
    }

    @Test void devolveTextoEVideos() throws Exception {
        var videos = new VideoAulaService() {
            @Override public List<Video> buscar(List<String> temas) {
                return List.of(new Video("divisão", "https://www.youtube.com/results?search_query=divis%C3%A3o+aula", null, null, null));
            }
        };
        var mvc = MockMvcBuilders.standaloneSetup(new IAController(new Desempenho(), videos)).build();
        mvc.perform(get("/ia/recomendacao/91/completa").param("idProva", "1").param("disciplina", "Matemática"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recomendacao").value("Revise divisão."))
                .andExpect(jsonPath("$.videos[0].tema").value("divisão"))
                .andExpect(jsonPath("$.videos[0].encontrado").value(false))
                .andExpect(jsonPath("$.videos[0].titulo").doesNotExist());
        mvc.perform(get("/ia/recomendacao/92/completa").param("idProva", "1").param("disciplina", "Astrologia"))
                .andExpect(status().isBadRequest());
    }
}
