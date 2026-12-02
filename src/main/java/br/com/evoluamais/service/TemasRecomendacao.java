package br.com.evoluamais.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Separa a secao "Temas para pesquisar:" do texto da IA. O texto exibido e
 * salvo fica sem a secao; os temas viram buscas de videoaula.
 */
public final class TemasRecomendacao {

    static final int MAX_TEMAS = 4;
    static final int MAX_TAMANHO = 60;
    private static final Pattern TITULO = Pattern.compile("(?iuU)^\\s*\\**\\s*temas?\\s+para\\s+pesquisar\\s*\\**\\s*:\\s*(.*)$");
    private static final Pattern ITEM = Pattern.compile("^\\s*(?:[-•*]|\\d+[.)])\\s*(.+)$");

    public record Separado(String texto, List<String> temas) {}

    private TemasRecomendacao() {}

    public static Separado separar(String analise) {
        if (analise == null) return new Separado("", List.of());
        String[] linhas = analise.split("\\R", -1);
        int inicio = -1;
        for (int i = 0; i < linhas.length; i++) {
            if (TITULO.matcher(linhas[i]).matches()) { inicio = i; break; }
        }
        if (inicio < 0) return new Separado(analise.trim(), List.of());

        Set<String> temas = new LinkedHashSet<>();
        Set<String> vistos = new LinkedHashSet<>();
        var titulo = TITULO.matcher(linhas[inicio]);
        if (titulo.matches() && !titulo.group(1).isBlank()) {
            for (String parte : titulo.group(1).split("[;,]")) adicionar(parte, temas, vistos);
        }
        for (int i = inicio + 1; i < linhas.length; i++) {
            if (linhas[i].isBlank()) continue;
            var item = ITEM.matcher(linhas[i]);
            if (!item.matches()) break;
            adicionar(item.group(1), temas, vistos);
        }

        StringBuilder texto = new StringBuilder();
        for (int i = 0; i < inicio; i++) texto.append(linhas[i]).append('\n');
        return new Separado(texto.toString().trim(), List.copyOf(new ArrayList<>(temas)));
    }

    /** Garante uma busca geral quando a IA omite ou malforma a lista de temas. */
    public static Separado separar(String analise, String temaAlternativo) {
        Separado separado = separar(analise);
        if (!separado.temas().isEmpty() || separado.texto().isBlank()) return separado;
        Set<String> temas = new LinkedHashSet<>();
        adicionar(temaAlternativo == null ? "" : temaAlternativo, temas, new LinkedHashSet<>());
        return new Separado(separado.texto(), List.copyOf(temas));
    }

    private static void adicionar(String bruto, Set<String> temas, Set<String> vistos) {
        if (temas.size() >= MAX_TEMAS) return;
        String tema = bruto.replace("**", "").replaceAll("[\"“”]", "").replaceAll("\\s+", " ").trim();
        tema = tema.replaceAll("[.;:]+$", "").trim();
        if (tema.isEmpty() || tema.length() > MAX_TAMANHO) return;
        if (vistos.add(tema.toLowerCase(Locale.ROOT))) temas.add(tema);
    }
}
