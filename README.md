# 🎓 Evolua+ — Plataforma Educacional com Inteligência Artificial

## 📚 Sobre o Projeto

O Evolua+ é uma aplicação educacional desenvolvida para auxiliar estudantes na preparação para provas, como ETEC, ENEM, vestibulares e concursos.

O projeto está alinhado à ODS 4 — Educação de Qualidade, buscando utilizar tecnologia e Inteligência Artificial para apoiar o processo de aprendizagem e fornecer ao estudante uma análise personalizada de seu desempenho.

Nesta etapa foi desenvolvido um MVP (Produto Mínimo Viável), concentrando o sistema nas funcionalidades essenciais para validar a proposta.

## 🎯 Funcionalidades principais do MVP

O MVP foi concentrado em três funcionalidades principais:

1. Realização e armazenamento de um simulado.
2. Cálculo do desempenho do estudante e análise dos erros utilizando Inteligência Artificial.
3. Geração, armazenamento e exibição de recomendações personalizadas de estudo.

O sistema também possui funcionalidades de apoio, como cadastro, login e identificação do estudante.

A etapa atual adiciona [simulados semanais ETEC](doc/ETEC_E_SIMULADOS.md): 40
questões mescladas por estudante, com uma nova seleção a cada sete dias, prioridade para inéditas, retomada das
respostas e correção ao concluir. O acervo oficial de 2017 a 2026 reúne 16
edições, 790 questões e 787 válidas. As 3 anuladas ficam fora da seleção.
A interface fica em `/simulados.html`. Ao abrir novamente dentro dos sete dias,
o estudante retoma as mesmas questões e respostas. A próxima liberação ocorre
na data de abertura mais sete dias, às 00h de Brasília.

## 🔔 Notificações de estudo

O painel possui uma central de notificações alinhada ao acompanhamento semanal do estudante. O sistema avisa quando a primeira tarefa está disponível, lembra o aluno de retomar um simulado não concluído após três dias e informa quando uma nova etapa semanal é liberada após sete dias.

Além dos avisos dentro do painel, o estudante pode autorizar notificações Web Push no próprio dispositivo. O recurso utiliza Service Worker e chaves VAPID; a permissão é solicitada somente após ação explícita do aluno. Consulte [a documentação de instalação e configuração](doc/NOTIFICACOES_SEMANAIS.md), incluindo as migrações SQL 08 e 09 e as variáveis de ambiente. Execute-as somente depois dos scripts de banco anteriores.

## 🤖 Inteligência Artificial

A Inteligência Artificial é utilizada para analisar o desempenho do estudante após a realização do simulado.

O sistema considera informações como:

- percentual de acertos;
- questões respondidas incorretamente;
- disciplina relacionada;
- desempenho registrado no banco de dados.

Essas informações são utilizadas para montar um prompt enviado a um modelo de IA por meio da API da OpenRouter.

A resposta gerada contém recomendações personalizadas de estudo e é armazenada no banco de dados para ser apresentada ao estudante.

A recomendação usa as respostas dos simulados semanais do objetivo atual do
estudante (percentual de acertos e até 12 erros mais recentes). A tabela
`resposta` do fluxo original é usada apenas quando ainda não há respostas
semanais. Cada estudante pode pedir uma nova recomendação a cada 30 segundos.
O modelo pode ser trocado pela variável opcional `OPENROUTER_MODEL`
(padrão: `openrouter/free`).

### Videoaulas na recomendação do painel

A recomendação da IA no painel termina com até 4 **temas para pesquisar**.
O servidor transforma cada tema em uma videoaula do YouTube; a IA nunca gera
os links, para não exibir endereços inventados.

- Com a variável opcional `YOUTUBE_API_KEY` (YouTube Data API v3), o servidor
  busca o vídeo mais relevante de cada tema, em português e com SafeSearch
  estrito, e mostra título, canal e miniatura. Cada busca consome 100 unidades
  da cota diária gratuita (10.000), ou seja, cerca de 100 temas por dia; os
  resultados ficam 24 h em memória.
- Sem a chave, ou se a API falhar, cada tema vira um link de busca no YouTube.

### Recomendação de estudo após o simulado

Ao finalizar o simulado semanal (ou revisá-lo pelo histórico), o quadro de
resultado mostra o botão **Gerar recomendação de estudo**. A IA analisa as
questões erradas (até 25), identifica a matéria e o assunto de cada uma
(usando a matéria cadastrada quando a prova informa, como no ENEM), aponta as
3 a 5 maiores dificuldades e monta um plano para os 7 dias até o próximo
simulado. Cada simulado gera a recomendação uma vez; ela fica em memória e
também é salva no histórico (`recomendacao_ia`). Simulados sem erros recebem
uma mensagem fixa, sem chamar a IA. Uma recomendação nova pode ser pedida a
cada 30 segundos.

### Dicas nas questões

Durante o simulado semanal, o botão **Pedir uma dica** gera, pela mesma IA,
uma orientação para a questão atual, sem entregar a resposta, em três
partes: **O que a questão pede**, **Exemplo parecido** (um exemplo inventado e
resolvido passo a passo, com outros números ou outra situação) e **Agora é com
você** (o primeiro passo na questão real). O gabarito
fica só no servidor; a dica passa por um filtro que recusa letras de
alternativas e o texto da alternativa correta e, em questões Certo/Errado,
frases que julguem a afirmação. Cada questão gera a dica uma
vez e ela é reaproveitada para todos os estudantes (em memória). Uma dica nova
pode ser pedida a cada 10 segundos, e o botão some depois que o simulado é
concluído.

## 🛠️ Tecnologias utilizadas

- Java 25
- Spring Boot 3.5.6
- Maven
- MySQL 8.0
- MySQL Workbench
- HTML
- CSS
- JavaScript
- OpenRouter API
- Web Push API, Service Worker e VAPID
- PWA (manifesto para instalação em dispositivos compatíveis)
- IntelliJ IDEA
- Git
- GitHub
- GitHub Projects

## 🗃️ Banco de Dados

O banco de dados utilizado pelo projeto é o MySQL.

O MVP original possui 9 entidades/tabelas principais:

1. Usuario
2. Estudante
3. Prova
4. Disciplina
5. Questao
6. Alternativa
7. Resposta
8. Desempenho
9. RecomendacaoIA

O fluxo semanal utiliza `simulado_diario` e `simulado_diario_questao`, totalizando
11 tabelas. Os nomes internos dessas duas tabelas foram preservados para manter
o histórico existente; a frequência é semanal e não exige migração SQL.
O MER abaixo ainda representa a versão original.

Essas entidades representam o núcleo necessário para o funcionamento do simulado, armazenamento das respostas, cálculo de desempenho e integração com Inteligência Artificial.

## 🗺️ Modelo Entidade-Relacionamento (MER)

O Modelo Entidade-Relacionamento foi obtido a partir do banco de dados utilizado pela aplicação.

![Modelo Entidade-Relacionamento do Evolua+](doc/EvoluaMais_MER.png)

O arquivo editável do modelo criado no MySQL Workbench também está disponível em:

`doc/EvoluaMais_MER.mwb`

## 🧩 Diagrama de Classes

O projeto utiliza Programação Orientada a Objetos e possui como principais classes de domínio:

```mermaid
classDiagram

class Usuario {
    -int idUsuario
    -String nome
    -String email
    -String senha
}

class Estudante {
    -int idEstudante
    -int idUsuario
    -int idProva
}

class Prova {
    -int idProva
    -String nome
    -String descricao
}

class Disciplina {
    -int idDisciplina
    -String nome
}

class Questao {
    -int idQuestao
    -String enunciado
    -String dificuldade
    -int idDisciplina
    -int idProva
}

class Alternativa {
    -int idAlternativa
    -String texto
    -boolean correta
    -int idQuestao
}

class Resposta {
    -int idResposta
    -int idEstudante
    -int idQuestao
    -int idAlternativa
    -boolean acertou
}

class Desempenho {
    -int idDesempenho
    -int idEstudante
    -int idDisciplina
    -double percentualAcerto
}

class RecomendacaoIA {
    -int idRecomendacao
    -int idEstudante
    -String analise
}

Usuario --> Estudante
Estudante --> Prova
Prova --> Questao
Disciplina --> Questao
Questao --> Alternativa
Estudante --> Resposta
Questao --> Resposta
Alternativa --> Resposta
Estudante --> Desempenho
Disciplina --> Desempenho
Estudante --> RecomendacaoIA
```

## 🏗️ Arquitetura

O back-end foi desenvolvido utilizando Java e Spring Boot.

A aplicação está organizada em camadas, incluindo:

- `model` — classes que representam as entidades do sistema;
- `repository` — acesso e persistência dos dados no MySQL;
- `service` — regras de negócio, cálculo de desempenho e integração com IA;
- `controller` — endpoints da aplicação;
- `config` — configuração da conexão com o banco de dados.

O front-end utiliza HTML, CSS e JavaScript e se comunica com o back-end através dos endpoints disponibilizados pela aplicação.

## 🔐 Configuração e Segurança

Informações sensíveis não são armazenadas diretamente no código-fonte.

Para executar o projeto, devem ser configuradas as seguintes variáveis de ambiente:

```text
OPENROUTER_API_KEY
DB_URL
DB_USUARIO
DB_SENHA
```

`DB_URL` é opcional no desenvolvimento local; sem ela, a aplicação utiliza
`jdbc:mysql://localhost:3306/evoluamais`. Para um banco remoto, configure a URL
JDBC fornecida pela hospedagem. O arquivo `.env.example` documenta as variáveis,
mas não é carregado automaticamente pela aplicação.

As senhas dos usuários são armazenadas utilizando hash BCrypt.

Após 5 tentativas de login erradas para o mesmo e-mail, ou 200 vindas do mesmo
IP, novas tentativas ficam bloqueadas por 15 minutos.

As chaves de API e credenciais do banco de dados não devem ser adicionadas ao repositório.

## 🔄 Fluxo principal da aplicação

O fluxo principal do MVP é:

`Estudante → Simulado → Respostas → Cálculo de desempenho → Análise pela IA → Recomendação personalizada`

Após responder às questões, as respostas são armazenadas no MySQL. O sistema calcula o percentual de acertos e identifica os erros. Esses dados são enviados para a integração com IA, que gera uma recomendação de estudo posteriormente armazenada e exibida ao estudante.

## 🌐 Diagrama de Contexto do Sistema — Nível 1

O Diagrama de Contexto apresenta uma visão geral do Evolua+ e das interações do sistema com elementos externos.

![Diagrama de Contexto](doc/Diagrama%20contexto%20do%20sistema.drawio.png)

## 🏗️ Diagrama de Contêiner — Nível 2

O Diagrama de Contêiner apresenta a arquitetura de alto nível, mostrando os principais componentes tecnológicos do sistema e como eles se comunicam.

![Diagrama de Contêiner](doc/Diagrama%20cont%C3%AAiner.drawio.png)

## 🚀 Execução do Projeto

Para executar o projeto:

1. Configure o banco MySQL `evoluamais`.
2. Configure as variáveis de ambiente `DB_USUARIO`, `DB_SENHA` e `OPENROUTER_API_KEY`.
3. Abra o projeto no IntelliJ IDEA.
4. Instale/carregue as dependências Maven.
5. Execute a classe `EvoluaMaisApplication`.
6. Acesse a aplicação pelo navegador.

## ☁️ Publicação na nuvem

O projeto inclui um Dockerfile para Java 25, configuração do Render Free e
scripts SQL baseados no MER. Consulte o [guia de publicação](doc/DEPLOY_NUVEM.md)
para conectar um MySQL remoto, importar os dados e configurar o acesso do grupo.

O [plano de importação das provas](doc/PLANO_IMPORTACAO_PROVAS.md) organiza as
quatro categorias e o contrato comum para os integrantes. Os scripts incluem
metadados de edição, caderno e fonte oficial. A importação ETEC e os simulados
semanais já estão implementados; as demais categorias precisam da carga e da
validação de seus acervos.

## 📌 Status

MVP funcional com:

- cadastro e login de estudante;
- realização de simulado;
- armazenamento das respostas;
- cálculo de desempenho;
- identificação de erros;
- integração com Inteligência Artificial;
- geração de recomendação personalizada;
- persistência da recomendação no banco de dados;
- documentação do banco através de MER.

## 🌱 ODS

O projeto está relacionado à:

**ODS 4 — Educação de Qualidade**

A proposta busca utilizar tecnologia para apoiar estudantes no processo de preparação e aprendizagem, oferecendo análise de desempenho e orientação personalizada.

## Concursos de nível médio

O catálogo preparado usa dez provas do PCI Concursos, com 364 questões e uma
anulada fora da seleção. Os simulados mantêm 40 questões por semana, alternativas
A–D ou A–E e salvamento de respostas. A tela mostra somente o recorte da questão
atual, incluindo o apoio necessário, em proporção original e com controle de zoom.

Consulte [fontes, recortes e substituição do catálogo](acervo/concursos/README_RECORTES.md).
A carga anterior permanece arquivada para auditoria e para consulta de históricos.

## Simulados semanais FUVEST

A 1ª fase da FUVEST tem dez edições disponíveis no catálogo de 2018 a 2027,
com 886 questões aptas para simulados semanais de 40 questões. Veja as fontes,
a importação e o fluxo do estudante em [FUVEST no Evolua+](doc/FUVEST_E_SIMULADOS.md).


### Boas-vindas e meta inicial de estudo
Ao salvar o primeiro objetivo, o aluno recebe uma mensagem de boas-vindas específica para ETEC, ENEM, FUVEST ou concurso, com dado histórico, contexto e fonte oficial. A seleção de objetivo já persistida controla a exibição inicial; mudar o objetivo ou entrar novamente não abre a recepção automaticamente. O botão "Sobre meu objetivo" permite reler a mensagem.
A meta inicial é pedagógica: 70% (28 acertos em 40 questões), igual para as quatro categorias. Aparece no painel, antes do simulado e no resultado/histórico dos concluídos. O percentual é acertos/total × 100; simulados em andamento não revelam acertos pela meta. A meta não representa nota de corte, TRI ou previsão de aprovação.
Os dados e o cálculo ficam em `src/main/resources/static/jornada.js`. As fontes oficiais são históricas e foram consultadas em 02/12/2026; futuras atualizações devem preservar ano, amostra/contexto e link. Teste dos fluxos: `node scripts/test_jornada_site.cjs`.
