const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict');
const code=fs.readFileSync('src/main/resources/static/painel.js','utf8').replace(/iniciar\(\);\s*$/,'');
async function run(){
 const nodes=new Map(),events=[],storage=new Map();
 const node=id=>{if(!nodes.has(id))nodes.set(id,{hidden:false,disabled:false,textContent:'',setAttribute(){},replaceChildren(){}});return nodes.get(id)};
 let subscription=null,subscriptionSaved=0;
 const registration={pushManager:{getSubscription:async()=>{events.push('subscription');return subscription},subscribe:async()=>{events.push('subscribe');return {toJSON:()=>({endpoint:'https://fcm.googleapis.com/test'}),unsubscribe:async()=>{events.push('unsubscribe')}}}}};
 const navigator={serviceWorker:{register:async()=>{events.push('register');return {}},ready:Promise.resolve(registration)}};
 const context=vm.createContext({console,Uint8Array,Promise,Map,Notification:{permission:'default',requestPermission:()=>{events.push('permission');context.Notification.permission='granted';return Promise.resolve('granted')}},
 navigator,localStorage:{getItem:k=>storage.get(k)||null,setItem:(k,v)=>storage.set(k,v),removeItem:k=>storage.delete(k)},
 window:{isSecureContext:true,PushManager:function(){},Notification:true,atob:s=>Buffer.from(s,'base64').toString('binary'),setInterval(){},location:{hash:'',replace(){}}},
 document:{getElementById:node,querySelectorAll:()=>[],visibilityState:'visible'},
 fetch:async(url,options={})=>{if(url.endsWith('/push/assinatura')&&options.method==='POST')subscriptionSaved++;return {ok:true,status:200,json:async()=>url.endsWith('/push/config')?{ativo:true,chavePublica:Buffer.alloc(65,1).toString('base64url')}:{sucesso:true}}}});
 vm.runInContext(fs.readFileSync('src/main/resources/static/jornada.js','utf8'),context);
 vm.runInContext(code,context);vm.runInContext('perfil={idEstudante:42}',context);
 await vm.runInContext('prepararPush()',context);
 assert.deepEqual(events,['register','subscription'],'preparação não pede permissão e aguarda worker ativo');
 events.length=0;
 await node('ativarPush').onclick();
 assert.equal(events[0],'permission','pedido de permissão acontece dentro do clique, antes de await');
 assert.equal(subscriptionSaved,1);
 assert.equal(storage.get('evoluaPushEstudante'),'42');
 assert(events.includes('subscribe'));
 subscription={unsubscribe:async()=>events.push('old-unsubscribe')};storage.set('evoluaPushEstudante','99');events.length=0;
 await vm.runInContext('prepararPush()',context);
 assert(events.includes('old-unsubscribe'),'não reutiliza inscrição de outra conta');
 assert.equal(node('ativarPush').textContent,'Ativar avisos');
 console.log('OK: consentimento explícito, Service Worker ativo e troca de conta conferidos.');
}
run().catch(e=>{console.error(e);process.exitCode=1});
