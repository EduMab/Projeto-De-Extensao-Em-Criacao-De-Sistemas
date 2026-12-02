const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict');
const code=fs.readFileSync('src/main/resources/static/visual.js','utf8');
class Node{constructor(){this.children=[];this.style={};this.hidden=false;this.textContent=''}append(...n){this.children.push(...n)}replaceChildren(...n){this.children=n}setAttribute(){}}
const chart=new Node(),status=new Node();const context={window:{},document:{getElementById:id=>id==='graficoEvolucao'?chart:status,createElement:()=>new Node()}};
vm.runInNewContext(code,context);const ui=context.window.EvoluaVisual;
ui.historico([{concluido:false,tipo:'ETEC',acertos:40},{concluido:true,tipo:'ENEM',acertos:30},{concluido:true,tipo:'ETEC',acertos:26},{concluido:true,tipo:'ETEC',acertos:0},{concluido:true,tipo:'ETEC',acertos:99},{concluido:true,tipo:'ETEC',acertos:NaN}],'ETEC');
assert.equal(chart.children.length,2);assert.equal(chart.children[0].children[0].textContent,'0%');assert.equal(chart.children[1].children[0].textContent,'65%');assert.equal(chart.hidden,false);
ui.historico([],'FUVEST');assert.equal(chart.hidden,true);assert.equal(chart.children.length,0);assert.match(status.textContent,/primeiro simulado/);
ui.historico([{concluido:true,acertos:28}],'ETEC');assert.equal(chart.children[0].children[0].textContent,'70%');
ui.erroHistorico();assert.equal(chart.hidden,true);assert.equal(chart.children.length,0);assert.match(status.textContent,/Não foi possível/);
for(const name of ['index.html','simulados.html','login.html','cadastro.html']){const html=fs.readFileSync('src/main/resources/static/'+name,'utf8'),ids=[...html.matchAll(/\bid="([^"]+)"/g)].map(m=>m[1]);assert.equal(ids.length,new Set(ids).size);assert.match(html,/visual.css\?v=visual-1/);}
console.log('OK: gráfico usa somente histórico concluído do objetivo; troca, ausência, zero e erro limpam os dados. IDs e tema consistentes.');
