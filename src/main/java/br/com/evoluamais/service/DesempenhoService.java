package br.com.evoluamais.service;

import br.com.evoluamais.model.Desempenho;
import br.com.evoluamais.model.DesempenhoResumo;
import br.com.evoluamais.model.Resposta;
import br.com.evoluamais.repository.DesempenhoRepository;
import br.com.evoluamais.repository.DesempenhoSemanalRepository;
import br.com.evoluamais.repository.RespostaRepository;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.util.List;

public class DesempenhoService {

    private final DesempenhoRepository repository;
    private final IAService iaService;
    private final RecomendacaoIAService recomendacaoIAService;
    private final RespostaRepository respostaRepository;
    private final DesempenhoSemanalRepository semanalRepository;

    public DesempenhoService() {

        this.repository =
                new DesempenhoRepository();

        this.iaService =
                new IAService();

        this.recomendacaoIAService =
                new RecomendacaoIAService();

        this.respostaRepository =
                new RespostaRepository();

        this.semanalRepository =
                new DesempenhoSemanalRepository();
    }

    private DesempenhoSemanalRepository.Resumo resumoSemanal(int idEstudante) {
        try {
            return semanalRepository.resumo(idEstudante);
        } catch (SQLException e) {
            LoggerFactory.getLogger(DesempenhoService.class)
                    .warn("Nao foi possivel ler o simulado semanal: {}", e.getClass().getSimpleName());
            return null;
        }
    }

    static String formatarErros(List<DesempenhoSemanalRepository.ErroQuestao> erros) {
        StringBuilder texto = new StringBuilder();
        for (var erro : erros) {
            texto.append("- ").append(erro.edicao() == null ? "Prova" : erro.edicao());
            if (erro.numero() != null) texto.append(", questão ").append(erro.numero());
            texto.append(": ").append(erro.trecho()).append('\n');
        }
        return texto.toString().trim();
    }

    public static final String SEM_RESPOSTAS =
            "Responda questões do simulado semanal para receber uma recomendação personalizada.";

    public String gerarRecomendacao(
            int idEstudante,
            int idProva,
            String disciplina) {
        return gerarRecomendacaoComTemas(idEstudante, idProva, disciplina).texto();
    }

    /** Recomendacao sem a secao de temas, mais os temas para buscar videoaulas. */
    public TemasRecomendacao.Separado gerarRecomendacaoComTemas(
            int idEstudante,
            int idProva,
            String disciplina) {

        double percentualAtual;
        int respondidas;
        String errosTexto;

        // O simulado semanal e o fluxo atual; a tabela resposta fica como alternativa legada.
        DesempenhoSemanalRepository.Resumo semanal = resumoSemanal(idEstudante);

        if (semanal != null && semanal.respondidas() > 0) {
            percentualAtual = semanal.percentual();
            respondidas = semanal.respondidas();
            repository.atualizarPercentual(idEstudante, percentualAtual);
            errosTexto = formatarErros(semanal.erros());
        } else {
            List<Resposta> respostas =
                    respostaRepository.buscarPorEstudanteEProva(idEstudante, idProva);
            if (respostas.isEmpty()) {
                return new TemasRecomendacao.Separado(SEM_RESPOSTAS, List.of());
            }
            percentualAtual = calcularPercentual(idEstudante, idProva);
            respondidas = respostas.size();
            errosTexto = String.join("\n",
                    respostaRepository.buscarErrosDetalhados(idEstudante, idProva));
        }

        String analise =
                iaService.gerarRecomendacao(
                        disciplina,
                        percentualAtual,
                        respondidas,
                        errosTexto
                );

        if (analise == null) {
            return new TemasRecomendacao.Separado("Não foi possível gerar a recomendação.", List.of());
        }

        TemasRecomendacao.Separado separado = TemasRecomendacao.separar(analise, disciplina + " revisão para provas");

        recomendacaoIAService.salvarRecomendacao(
                idEstudante,
                separado.texto()
        );

        return separado;
    }

    public double calcularPercentual(
            int idEstudante,
            int idProva) {

        List<Resposta> respostas =
                respostaRepository.buscarPorEstudanteEProva(
                        idEstudante,
                        idProva
                );

        if (respostas.isEmpty()) {
            return 0;
        }

        int acertos = 0;

        for (Resposta resposta : respostas) {

            if (resposta.isAcertou()) {
                acertos++;
            }
        }

        double percentual =
                ((double) acertos / respostas.size()) * 100;

        repository.atualizarPercentual(
                idEstudante,
                percentual
        );

        return percentual;
    }

    public double obterPercentual(int idEstudante) {

        Desempenho desempenho =
                repository.buscarPorEstudante(
                        idEstudante
                );

        if (desempenho == null) {
            return 0;
        }

        return desempenho.getPercentualAcerto();
    }

    public int obterQuantidadeRespostas(int idEstudante) {

        List<Resposta> respostas =
                respostaRepository.buscarPorEstudante(
                        idEstudante
                );

        return respostas.size();
    }

    public int obterQuantidadeAcertos(int idEstudante) {

        List<Resposta> respostas =
                respostaRepository.buscarPorEstudante(
                        idEstudante
                );

        int acertos = 0;

        for (Resposta resposta : respostas) {

            if (resposta.isAcertou()) {
                acertos++;
            }
        }

        return acertos;
    }

    public int obterQuantidadeErros(int idEstudante) {

        List<Resposta> respostas =
                respostaRepository.buscarPorEstudante(
                        idEstudante
                );

        int erros = 0;

        for (Resposta resposta : respostas) {

            if (!resposta.isAcertou()) {
                erros++;
            }
        }

        return erros;
    }

    public DesempenhoResumo obterResumo(int idEstudante) {

        double percentual =
                obterPercentual(idEstudante);

        int respostas =
                obterQuantidadeRespostas(idEstudante);

        int acertos =
                obterQuantidadeAcertos(idEstudante);

        int erros =
                obterQuantidadeErros(idEstudante);

        DesempenhoResumo resumo =
                new DesempenhoResumo();

        resumo.setPercentual(percentual);
        resumo.setTotalRespostas(respostas);
        resumo.setAcertos(acertos);
        resumo.setErros(erros);

        return resumo;
    }
}