const fs = require("node:fs"), vm = require("node:vm"), assert = require("node:assert/strict");
const base = "src/main/resources/static/";
const jornadaCode = fs.readFileSync(base + "jornada.js", "utf8");
const jornada = require("../" + base + "jornada.js");
const painelCode = fs.readFileSync(base + "painel.js", "utf8").replace(/iniciar\(\);\s*$/, "");
const simCode = fs.readFileSync(base + "simulados.js", "utf8").replace(/inicializar\(\);\s*$/, "");
const painelHtml = fs.readFileSync(base + "index.html", "utf8");
const simHtml = fs.readFileSync(base + "simulados.html", "utf8");

for (const [html, code, script] of [[painelHtml, painelCode, "painel.js"], [simHtml, simCode, "simulados.js"]]) {
  const ids = [...html.matchAll(/\bid="([^"]+)"/g)].map(m => m[1]);
  assert.equal(new Set(ids).size, ids.length, "IDs únicos");
  for (const match of code.matchAll(/\$\("([^"]+)"\)/g)) assert(ids.includes(match[1]), "Elemento ausente: " + match[1]);
  assert(html.indexOf('src="/jornada.js?') < html.indexOf('src="/' + script + '?'), "Helper antes da aplicação");
}
assert.equal(jornada.porcentagem, 70);
for (const [acertos, percentual, atingida, faltam] of [[0,0,false,28],[27,67.5,false,1],[28,70,true,0],[40,100,true,0]]) {
  const r = jornada.meta(acertos,40);
  assert.equal(r.minimo,28); assert.equal(r.percentual,percentual); assert.equal(r.atingida,atingida); assert.equal(r.faltam,faltam);
}
assert.equal(jornada.meta(21,30).percentual,70);
assert.equal(jornada.meta(0,35).minimo,25,"Arredonda o número de acertos necessário para cima");
assert.equal(jornada.meta(NaN).acertos,0); assert.equal(jornada.meta(-1).acertos,0); assert.equal(jornada.meta(99).acertos,40);
assert(jornada.observacao("ENEM").includes("TRI"));
for (const tipo of ["ETEC","ENEM","FUVEST","CONCURSO"]) {
  const d = jornada.objetivos[tipo];
  assert(d.titulo && d.mensagem && d.destaque && d.contexto);
  assert.match(d.url,/^https:\/\/(www\.cps\.sp\.gov\.br|www\.gov\.br|www\.fuvest\.br)\//);
  assert.match(d.contexto + d.fonte,/20\d{2}/,"Dado com ano/contexto");
}

function ambiente(html, code, objetivo = null, falhar = false, historico = []) {
  const nodes = new Map();
  let document;
  class Node {
    constructor(tag = "div", id = "") {this.tagName=tag;this.id=id;this.children=[];this._text="";this.hidden=false;this.disabled=false;this.dataset={};this.attrs={};this.style={setProperty(){}};this.classList={add(){},remove(){},toggle(){}};}
    set textContent(value) {this._text=String(value);this.children=[];}
    get textContent() {return this._text+this.children.map(c=>typeof c==="string"?c:c.textContent).join("");}
    append(...x) {this.children.push(...x);}
    replaceChildren(...x) {this._text="";this.children=[...x];}
    setAttribute(k,v) {this.attrs[k]=String(v);}
    focus() {document.activeElement=this;}
    scrollIntoView() {}
    querySelector(tag) {return this.children.find(n=>n.tagName===tag)||new Node(tag);}
  }
  for (const m of html.matchAll(/<([a-z][\w-]*)\b([^>]*\bid="([^"]+)"[^>]*)>/gi)) {
    const n = new Node(m[1],m[3]); n.hidden=/\bhidden\b/.test(m[2]);nodes.set(m[3],n);
  }
  document={activeElement:null,visibilityState:"visible",getElementById:id=>{assert(nodes.has(id),"ID inválido "+id);return nodes.get(id);},
    createElement:tag=>new Node(tag),querySelectorAll:()=>[],querySelector:selector=>selector.includes(":checked")?{checked:true,value:"ETEC"}:null};
  let perfil={idEstudante:700,nome:'Aluno <img src=x>',objetivo,iaDisponivel:false,idProva:1,
    objetivos:["ETEC","ENEM","FUVEST","CONCURSO"].map(codigo=>({codigo,nome:jornada.objetivos[codigo].nome,descricao:"Preparação",simuladoDisponivel:true}))};
  const requests=[];
  const ctx=vm.createContext({console,Map,Promise,URLSearchParams,Uint8Array,document,
    localStorage:{getItem(){return null;},setItem(){},removeItem(){},clear(){}},navigator:{},
    window:{location:{hash:"",replace(){},assign(){}},setInterval(){}},
    fetch:async(url,options={})=>{
      requests.push({url,method:options.method||"GET"});
      let body={};
      if(url==="/api/perfil/objetivo") {
        if(falhar)return {ok:false,status:503,json:async()=>({message:"Falha simulada"})};
        perfil={...perfil,objetivo:JSON.parse(options.body).objetivo};body=perfil;
      } else if(url==="/api/perfil")body=perfil;
      else if(url==="/api/notificacoes")body={naoLidas:0,notificacoes:[]};
      else if(url.includes("/historico"))body=historico;
      else if(url.includes("/acervo"))body={questoesAtivas:100,edicoes:2};
      return {ok:true,status:200,json:async()=>JSON.parse(JSON.stringify(body))};
    }});
  vm.runInContext(jornadaCode,ctx);
  vm.runInContext(code,ctx);
  ctx.fixture=JSON.parse(JSON.stringify(perfil));
  return {ctx,nodes,requests,document};
}
async function main() {
  for(const tipo of ["ETEC","ENEM","FUVEST","CONCURSO"]) {
    const env=ambiente(painelHtml,painelCode);
    vm.runInContext("perfil=fixture;renderizar()",env.ctx);
    assert.equal(env.nodes.get("boasVindas").hidden,false);
    await vm.runInContext("salvarObjetivo("+JSON.stringify(tipo)+")",env.ctx);
    assert.equal(env.nodes.get("recepcao").hidden,false,"Recepção na primeira escolha "+tipo);
    assert.equal(env.nodes.get("painel").hidden,true);
    assert.equal(env.nodes.get("recepcaoNome").textContent,"Aluno <img src=x>","Nome tratado como texto");
    assert.equal(env.nodes.get("recepcaoFonte").href,jornada.objetivos[tipo].url);
    assert.equal(env.document.activeElement.id,"recepcaoTitulo");
    vm.runInContext("fecharRecepcao()",env.ctx);
    assert.equal(env.nodes.get("recepcao").hidden,true); assert.equal(env.nodes.get("painel").hidden,false);
    env.nodes.get("recomendacao").textContent="Texto a preservar";
    await env.nodes.get("reverBoasVindas").onclick();
    vm.runInContext("fecharRecepcao()",env.ctx);
    assert.equal(env.nodes.get("recomendacao").textContent,"Texto a preservar","Reler boas-vindas preserva a recomendação");
    const outro=tipo==="ENEM"?"ETEC":"ENEM";
    await vm.runInContext("salvarObjetivo("+JSON.stringify(outro)+")",env.ctx);
    assert.equal(env.nodes.get("recepcao").hidden,true,"Troca posterior não abre automaticamente");
  }
  const antiga=ambiente(painelHtml,painelCode,"ETEC",false,[
    {id:99,tipo:"ETEC",concluido:false,acertos:40},{id:98,tipo:"ETEC",concluido:true,acertos:27},{id:97,tipo:"ENEM",concluido:true,acertos:40}]);
  vm.runInContext("perfil=fixture;renderizar()",antiga.ctx);
  await vm.runInContext("carregarDados(versao)",antiga.ctx);
  assert.equal(antiga.nodes.get("recepcao").hidden,true,"Acesso posterior não abre automaticamente");
  assert.equal(antiga.nodes.get("metaBarra").value,67.5);
  assert(antiga.nodes.get("metaStatus").textContent.includes("Faltou 1 acerto"),"Só usa resultado concluído deste objetivo");
  const falha=ambiente(painelHtml,painelCode,null,true);
  vm.runInContext("perfil=fixture;renderizar()",falha.ctx);
  await vm.runInContext('salvarObjetivo("ETEC")',falha.ctx);
  assert.equal(falha.nodes.get("recepcao").hidden,true,"Sem recepção quando o objetivo não foi salvo");

  for(const acertos of [0,27,28,40]) {
    const env=ambiente(simHtml,simCode,"ENEM");
    env.ctx.tentativa={id:77,concluido:true,acertos,percentual:acertos/40*100,questoes:Array.from({length:40},()=>({}))};
    vm.runInContext('objetivo="ENEM";simulado=tentativa;resultado()',env.ctx);
    const texto=env.nodes.get("resultado").textContent;
    assert(texto.includes("TRI"));
    assert.equal(texto.includes("Meta de 70% atingida!"),acertos>=28);
    if(acertos<28)assert(texto.includes(acertos===27 ? "Faltou 1 acerto" : "Faltaram "+(28-acertos)+" acertos"));
  }
  const emCurso=ambiente(simHtml,simCode,"ETEC");
  emCurso.ctx.tentativa={id:1,concluido:false,acertos:40,percentual:100};
  vm.runInContext("simulado=tentativa;resultado()",emCurso.ctx);
  assert.equal(emCurso.nodes.get("resultado").children.length,0,"Não revela acertos em andamento");
  console.log("OK: quatro objetivos, primeira escolha, retorno, releitura, falha no salvamento, fontes, meta 70%/28, limites e privacidade do resultado.");
}
main().catch(e=>{console.error(e);process.exitCode=1;});
