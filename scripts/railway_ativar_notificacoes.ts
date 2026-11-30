import { SQL } from "bun";

// Executar somente após backup confirmado, na função administrativa existente.
// Não lê senhas de alunos, não altera acervo, estudantes, respostas ou snapshots.
const env=Bun.env;
if(env.DB_NAME!=="evoluamais" || !env.DB_ROOT_PASSWORD)
    throw Error("Banco administrativo esperado não configurado.");
if(env.BACKUP_NOTIFICACOES_CONFIRMADO!=="sim")
    throw Error("Confirme um backup do banco antes de aplicar a migração de notificações.");
const sql=new SQL({adapter:"mysql",hostname:env.DB_HOST,port:Number(env.DB_PORT||3306),
    database:env.DB_NAME,username:"root",password:env.DB_ROOT_PASSWORD,tls:"require",
    max:1,connectionTimeout:15});
let travado=false;
try{
    const lock=await sql.unsafe("SELECT GET_LOCK('evolua_notificacoes_migracao',15) ok");
    if(Number(lock[0].ok)!==1)throw Error("Outra migração de notificações está em andamento.");
    travado=true;
    const base=await sql.unsafe("SELECT TABLE_NAME FROM information_schema.TABLES WHERE TABLE_SCHEMA='evoluamais' AND TABLE_NAME IN ('estudante','simulado_diario')");
    const objetivo=await sql.unsafe("SELECT COLUMN_NAME FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='evoluamais' AND TABLE_NAME='estudante' AND COLUMN_NAME='objetivo_prova'");
    if(base.length!==2 || objetivo.length!==1)throw Error("Migrações anteriores até 07 precisam estar aplicadas.");
    const usuario=await sql.unsafe("SELECT User FROM mysql.user WHERE User='evolua_app' AND Host='%'");
    if(usuario.length!==1)throw Error("Usuário de aplicação esperado não encontrado.");
    await sql.unsafe("-- Migracao aditiva: central de notificacoes semanais do Evolua+.\n-- Execute apos database/07_simulados_por_categoria.sql, uma unica vez.\nCREATE TABLE IF NOT EXISTS notificacao (\n    id_notificacao BIGINT NOT NULL AUTO_INCREMENT,\n    id_estudante INT NOT NULL,\n    chave VARCHAR(180) NOT NULL,\n    tipo VARCHAR(30) NOT NULL,\n    titulo VARCHAR(150) NOT NULL,\n    mensagem VARCHAR(500) NOT NULL,\n    link VARCHAR(255) NOT NULL DEFAULT '/simulados.html',\n    criada_em DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,\n    lida_em DATETIME DEFAULT NULL,\n    PRIMARY KEY (id_notificacao),\n    UNIQUE KEY uq_notificacao_estudante_chave (id_estudante, chave),\n    KEY idx_notificacao_estudante_data (id_estudante, criada_em),\n    CONSTRAINT fk_notificacao_estudante FOREIGN KEY (id_estudante)\n        REFERENCES estudante(id_estudante) ON DELETE CASCADE\n) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;\n");
    const definitions={
        push_enviada_em:"DATETIME DEFAULT NULL",
        push_tentativas:"INT NOT NULL DEFAULT 0",
        push_ultimo_erro:"VARCHAR(255) DEFAULT NULL"
    };
    const atual=await sql.unsafe("SELECT COLUMN_NAME FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='evoluamais' AND TABLE_NAME='notificacao'");
    const nomes=new Set(atual.map((r:any)=>r.COLUMN_NAME));
    for(const [nome,tipo] of Object.entries(definitions))
        if(!nomes.has(nome))await sql.unsafe("ALTER TABLE evoluamais.notificacao ADD COLUMN "+nome+" "+tipo);
    await sql.unsafe("CREATE TABLE IF NOT EXISTS push_subscription (\n    id_assinatura BIGINT NOT NULL AUTO_INCREMENT,\n    id_estudante INT NOT NULL,\n    endpoint TEXT NOT NULL,\n    endpoint_hash CHAR(64) NOT NULL,\n    p256dh VARCHAR(200) NOT NULL,\n    auth VARCHAR(100) NOT NULL,\n    criada_em DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,\n    atualizada_em DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,\n    PRIMARY KEY (id_assinatura),\n    UNIQUE KEY uq_push_endpoint_hash (endpoint_hash),\n    KEY idx_push_estudante (id_estudante),\n    CONSTRAINT fk_push_estudante FOREIGN KEY (id_estudante)\n        REFERENCES estudante(id_estudante) ON DELETE CASCADE\n) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;\n");
    await sql.unsafe("GRANT SELECT, INSERT, UPDATE ON evoluamais.notificacao TO 'evolua_app'@'%'");
    await sql.unsafe("GRANT SELECT, INSERT, UPDATE, DELETE ON evoluamais.push_subscription TO 'evolua_app'@'%'");
    const colunas=await sql.unsafe("SELECT COLUMN_NAME FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='evoluamais' AND TABLE_NAME='notificacao' AND COLUMN_NAME LIKE 'push_%'");
    const tabelas=await sql.unsafe("SELECT TABLE_NAME FROM information_schema.TABLES WHERE TABLE_SCHEMA='evoluamais' AND TABLE_NAME IN ('notificacao','push_subscription')");
    if(colunas.length!==3 || tabelas.length!==2)throw Error("Conferência da migração incompleta.");
    const grants=await sql.unsafe("SHOW GRANTS FOR 'evolua_app'@'%'");
    console.log(JSON.stringify({status:"OK",operacao:"MIGRACAO_NOTIFICACOES",tabelas:2,colunasPush:3,grants}));
}catch(error:any){console.error(JSON.stringify({status:"ERRO",codigo:error.code||null,mensagem:error.message}));process.exitCode=1;}
finally{if(travado)await sql.unsafe("SELECT RELEASE_LOCK('evolua_notificacoes_migracao')");await sql.close();}
