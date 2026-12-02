package br.com.evoluamais.service;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Intervalo minimo entre recomendacoes do mesmo estudante. Cada clique chama
 * uma API externa e grava uma linha no banco; o limite evita cliques repetidos
 * e protege a cota da chave da OpenRouter.
 */
public class LimiteRecomendacao {

    private final Duration intervalo;
    private final ConcurrentHashMap<Integer, Instant> ultimaPorEstudante = new ConcurrentHashMap<>();

    public LimiteRecomendacao(Duration intervalo) {
        this.intervalo = intervalo;
    }

    /** Registra a tentativa e devolve true quando o intervalo ja passou. */
    public boolean permitir(int idEstudante, Instant agora) {
        boolean[] permitido = {false};
        ultimaPorEstudante.compute(idEstudante, (id, anterior) -> {
            if (anterior == null || !agora.isBefore(anterior.plus(intervalo))) {
                permitido[0] = true;
                return agora;
            }
            return anterior;
        });
        if (ultimaPorEstudante.size() > 10_000) {
            Instant limite = agora.minus(intervalo);
            ultimaPorEstudante.values().removeIf(instante -> instante.isBefore(limite));
        }
        return permitido[0];
    }

    public long segundosRestantes(int idEstudante, Instant agora) {
        Instant anterior = ultimaPorEstudante.get(idEstudante);
        if (anterior == null) return 0;
        long restantes = Duration.between(agora, anterior.plus(intervalo)).toSeconds();
        return Math.max(restantes, 0);
    }
}
