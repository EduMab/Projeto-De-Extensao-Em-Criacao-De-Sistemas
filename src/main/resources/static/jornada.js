"use strict";
var EvoluaJornada = (() => {
  const porcentagem = 70;
  const objetivos = {
  "ETEC": {
    "nome": "ETEC",
    "titulo": "Seu futuro profissional começa com o próximo passo.",
    "mensagem": "Você escolheu investir na sua formação técnica e abrir novas possibilidades para o seu futuro. Cada questão resolvida fortalece sua base. Não precisa saber tudo hoje: comece, aprenda com os erros e avance no seu ritmo.",
    "destaque": "77%",
    "dado": "dos egressos de Etecs entrevistados declararam estar no mercado de trabalho.",
    "contexto": "Pesquisa WebSAI 2023, com egressos de 2020. O percentual descreve os participantes da pesquisa, não uma garantia individual de emprego.",
    "fonte": "Centro Paula Souza · publicado em 01/05/2024",
    "url": "https://www.cps.sp.gov.br/cursos-das-etecs-e-fatecs-promovem-qualificacao-profissional-e-empregabilidade/",
    "nota": "A classificação oficial depende de curso, unidade, turno e regras do Vestibulinho. Esta é uma meta de estudo do Evolua+."
  },
  "ENEM": {
    "nome": "ENEM",
    "titulo": "Uma preparação que pode abrir novos caminhos.",
    "mensagem": "Sua escolha pelo Enem é um passo em direção ao ensino superior. Transforme esse objetivo em pequenas ações: pratique, descubra o que precisa revisar e volte para acompanhar sua evolução. O próximo acerto começa com o que você aprende hoje.",
    "destaque": "274 mil+",
    "dado": "vagas foram ofertadas pelo Sisu na edição de 2026.",
    "contexto": "O Sisu utiliza resultados do Enem na seleção para instituições públicas de ensino superior. Este dado se refere à edição de 2026, não a inscrições abertas.",
    "fonte": "Governo Federal / Secom · Sisu 2026",
    "url": "https://www.gov.br/secom/pt-br/acompanhe-a-secom/noticias/2026/01/sisu-2026-99-das-vagas-sao-preenchidas-na-chamada-regular/",
    "nota": "Percentual de acertos do treino. A nota oficial do Enem usa a TRI: 70% de acertos não equivale a uma nota fixa nem a 700 pontos."
  },
  "FUVEST": {
    "nome": "FUVEST",
    "titulo": "Seu caminho até a universidade começa agora.",
    "mensagem": "Preparar-se para a Fuvest é construir conhecimento, interpretação e confiança a cada semana. Um resultado é um ponto de partida, não um limite. Use cada simulado para reconhecer seus avanços e escolher o próximo assunto a dominar.",
    "destaque": "8.147",
    "dado": "vagas foram anunciadas na USP pelo Vestibular FUVEST 2027.",
    "contexto": "Quantidade anunciada para a edição 2027. As opções de carreira e as modalidades de concorrência seguem regras próprias.",
    "fonte": "FUVEST · publicado em 06/10/2026",
    "url": "https://www.fuvest.br/fuvest-2027-inscricoes-para-o-vestibular-da-usp-terminam-nesta-sexta-09-10/",
    "nota": "A seleção oficial considera carreira, modalidade e fases do vestibular. O percentual deste simulado não é uma previsão de classificação."
  },
  "CONCURSO": {
    "nome": "Concurso público",
    "titulo": "Seu próximo projeto de carreira começa com constância.",
    "mensagem": "Você escolheu se preparar para uma carreira no serviço público. Organizar os estudos e entender os próprios erros fazem parte desse caminho. Comece com uma meta possível de acompanhar e transforme cada semana em mais experiência para a próxima prova.",
    "destaque": "3.652",
    "dado": "vagas foram ofertadas no CPNU 2, edição de 2025.",
    "contexto": "Um exemplo de seleção pública: as vagas daquela edição foram distribuídas em 32 órgãos. Cada concurso tem seus próprios cargos, requisitos e etapas.",
    "fonte": "Ministério da Gestão · CPNU 2 (2025)",
    "url": "https://www.gov.br/gestao/pt-br/concursonacional/cpnu-2/informacoes-gerais/",
    "nota": "Pesos, penalizações, critérios de eliminação e classificação dependem do edital. Aqui, a meta acompanha o percentual de acertos do treino."
  }
};

  function meta(acertos = 0, total = 40) {
    const quantidade = Number.isInteger(total) && total > 0 ? total : 40;
    const corretas = Number.isFinite(acertos) ? Math.min(quantidade, Math.max(0, Math.trunc(acertos))) : 0;
    const minimo = Math.ceil(quantidade * porcentagem / 100);
    return Object.freeze({porcentagem, total: quantidade, acertos: corretas, minimo,
      percentual: corretas / quantidade * 100, atingida: corretas >= minimo,
      faltam: Math.max(0, minimo - corretas)});
  }
  function observacao(objetivo) {
    return objetivos[objetivo]?.nota || "Meta de estudo do Evolua+, sem equivalência com nota de corte oficial.";
  }
  Object.values(objetivos).forEach(Object.freeze);
  return Object.freeze({porcentagem, objetivos: Object.freeze(objetivos), meta, observacao});
})();
if (typeof module !== "undefined" && module.exports) module.exports = EvoluaJornada;
