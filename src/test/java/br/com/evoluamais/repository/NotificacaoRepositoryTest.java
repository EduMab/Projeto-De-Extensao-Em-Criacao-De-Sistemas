package br.com.evoluamais.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.sql.*;
import java.time.LocalDate;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class NotificacaoRepositoryTest {
    private String url;
    private NotificacaoRepository repo;
    private final LocalDate hoje = LocalDate.of(2026,11,30);

    @BeforeEach void preparar() throws Exception {
        url="jdbc:h2:mem:"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1";
        repo=new NotificacaoRepository(()->DriverManager.getConnection(url));
        try(var c=DriverManager.getConnection(url);var s=c.createStatement()) {
            s.execute("CREATE TABLE estudante(id_estudante INT PRIMARY KEY,objetivo_prova VARCHAR(20))");
            s.execute("CREATE TABLE prova(id_prova INT PRIMARY KEY,tipo VARCHAR(20),status_importacao VARCHAR(20))");
            s.execute("CREATE TABLE questao(id_questao INT PRIMARY KEY,id_prova INT,anulada INT,conteudo_json VARCHAR(100))");
            s.execute("CREATE TABLE simulado_diario(id_simulado BIGINT PRIMARY KEY,id_estudante INT,tipo VARCHAR(20),data_simulado DATE,concluido_em TIMESTAMP)");
            s.execute("CREATE TABLE notificacao(id_notificacao BIGINT AUTO_INCREMENT PRIMARY KEY,id_estudante INT,chave VARCHAR(180),tipo VARCHAR(30),titulo VARCHAR(150),mensagem VARCHAR(500),link VARCHAR(255),criada_em TIMESTAMP,lida_em TIMESTAMP,UNIQUE(id_estudante,chave))");
            String[] tipos={"ETEC","ENEM","FUVEST","CONCURSO"};
            for(int n=1;n<=tipos.length;n++){
                s.execute("INSERT INTO estudante VALUES("+n+",'"+tipos[n-1]+"')");
                s.execute("INSERT INTO prova VALUES("+n+",'"+tipos[n-1]+"','VALIDADA')");
                for(int q=1;q<=40;q++)s.execute("INSERT INTO questao VALUES("+(n*100+q)+","+n+",0,'{}')");
            }
        }
    }

    @Test void contemplaQuatroObjetivosSemDuplicarAvisos() {
        assertEquals(4,repo.gerarPendentes(hoje));
        assertEquals(0,repo.gerarPendentes(hoje));
        for(int id=1;id<=4;id++)assertEquals(1,repo.listar(id).get("naoLidas"));
    }

    @Test void primeiroAcessoConsultaApenasAlunoDaSessao() {
        assertEquals(1,repo.gerarPendentes(2,hoje));
        assertEquals(1,repo.listar(2).get("naoLidas"));
        assertEquals(0,repo.listar(1).get("naoLidas"));
    }

    @Test void naoAnunciaCategoriaComAcervoInsuficienteOuNaoValidado() throws Exception {
        try(var c=DriverManager.getConnection(url);var s=c.createStatement()){
            s.execute("UPDATE prova SET status_importacao='RASCUNHO' WHERE id_prova=2");
            s.execute("UPDATE questao SET anulada=1 WHERE id_prova=3");
            s.execute("DELETE FROM questao WHERE id_questao=440");
        }
        assertEquals(1,repo.gerarPendentes(hoje));
        for(int id=2;id<=4;id++)assertEquals(0,repo.listar(id).get("naoLidas"));
    }

    @Test void lembraApenasAposTresDiasENovaEtapaAposSete() throws Exception {
        try(var c=DriverManager.getConnection(url);var s=c.createStatement()){
            s.execute("INSERT INTO simulado_diario VALUES(1,1,'ETEC',DATE '2026-11-27',NULL)");
            s.execute("INSERT INTO simulado_diario VALUES(2,2,'ENEM',DATE '2026-11-27',CURRENT_TIMESTAMP)");
        }
        assertEquals(0,repo.gerarPendentes(1,hoje.minusDays(1)));
        assertEquals(1,repo.gerarPendentes(1,hoje));
        assertEquals(0,repo.gerarPendentes(1,hoje.plusDays(1)));
        assertEquals(0,repo.gerarPendentes(2,hoje));
        assertEquals(1,repo.gerarPendentes(1,hoje.plusDays(4)));
        assertEquals(1,repo.gerarPendentes(2,hoje.plusDays(4)));
        assertEquals(0,repo.gerarPendentes(2,hoje.plusDays(5)));
    }

    @Test void leituraNaoPermiteAlterarAvisoDeOutroAlunoEContaTodoHistorico() throws Exception {
        try(var c=DriverManager.getConnection(url);var s=c.createStatement()){
            for(int n=1;n<=31;n++)s.execute("INSERT INTO notificacao(id_estudante,chave,tipo,titulo,mensagem,link,criada_em) VALUES(1,'teste"+n+"','TAREFA_SEMANAL','Titulo','Mensagem','/simulados.html',CURRENT_TIMESTAMP)");
        }
        var dados=repo.listar(1);
        assertEquals(31,dados.get("naoLidas"));
        assertEquals(30,((java.util.List<?>)dados.get("notificacoes")).size());
        var erro=assertThrows(ResponseStatusException.class,()->repo.marcarLida(2,1));
        assertEquals(404,erro.getStatusCode().value());
        repo.marcarLida(1,1);repo.marcarLida(1,1);
        assertEquals(30,repo.listar(1).get("naoLidas"));
        repo.marcarTodasLidas(1);
        assertEquals(0,repo.listar(1).get("naoLidas"));
    }
}
