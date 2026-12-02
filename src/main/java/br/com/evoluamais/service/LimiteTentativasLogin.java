package br.com.evoluamais.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bloqueio temporario apos falhas de login seguidas, por e-mail e por IP.
 * Fica em memoria: reiniciar o servidor zera os contadores, o que basta para
 * dificultar tentativas automatizadas de senha no plano gratuito do Render.
 */
public class LimiteTentativasLogin {

    private record Janela(Instant inicio, int falhas) {}

    private final int maxPorEmail;
    private final int maxPorIp;
    private final Duration janela;
    private final ConcurrentHashMap<String, Janela> falhas = new ConcurrentHashMap<>();

    public LimiteTentativasLogin(int maxPorEmail, int maxPorIp, Duration janela) {
        this.maxPorEmail = maxPorEmail;
        this.maxPorIp = maxPorIp;
        this.janela = janela;
    }

    private static String chaveEmail(String email) {
        return "e:" + (email == null ? "" : email.trim().toLowerCase(Locale.ROOT));
    }

    private static String chaveIp(String ip) {
        return "ip:" + (ip == null ? "" : ip);
    }

    /** Segundos ate liberar novas tentativas; 0 quando o login esta permitido. */
    public long segundosBloqueado(String email, String ip, Instant agora) {
        return Math.max(restante(chaveEmail(email), maxPorEmail, agora), restante(chaveIp(ip), maxPorIp, agora));
    }

    public void registrarFalha(String email, String ip, Instant agora) {
        incrementar(chaveEmail(email), agora);
        incrementar(chaveIp(ip), agora);
        if (falhas.size() > 50_000) {
            falhas.entrySet().removeIf(e -> expirada(e.getValue(), agora));
        }
    }

    public void registrarSucesso(String email) {
        falhas.remove(chaveEmail(email));
    }

    private boolean expirada(Janela j, Instant agora) {
        return !agora.isBefore(j.inicio().plus(janela));
    }

    private void incrementar(String chave, Instant agora) {
        falhas.compute(chave, (k, atual) ->
                atual == null || expirada(atual, agora) ? new Janela(agora, 1) : new Janela(atual.inicio(), atual.falhas() + 1));
    }

    private long restante(String chave, int maximo, Instant agora) {
        Janela j = falhas.get(chave);
        if (j == null || j.falhas() < maximo || expirada(j, agora)) return 0;
        return Math.max(1, Duration.between(agora, j.inicio().plus(janela)).toSeconds());
    }
}
