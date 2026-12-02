package br.com.evoluamais.controller;

import br.com.evoluamais.service.DesempenhoService;
import br.com.evoluamais.service.LimiteRecomendacao;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import br.com.evoluamais.model.DesempenhoResumo;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

@RestController
@RequestMapping("/ia")
public class IAController {

    /** Mesmas opcoes do seletor do painel; o valor vai para o prompt da IA. */
    static final Set<String> DISCIPLINAS = Set.of(
            "Matemática", "Português", "História", "Geografia", "Biologia", "Física", "Química");

    private final DesempenhoService desempenhoService;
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
        this.desempenhoService = new DesempenhoService();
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