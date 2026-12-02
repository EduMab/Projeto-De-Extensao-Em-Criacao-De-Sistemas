package br.com.evoluamais.service;

import br.com.evoluamais.repository.DesempenhoSemanalRepository.ErroQuestao;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DesempenhoServiceFormatacaoTest {
    @Test void formataErrosComEdicaoENumero() {
        String texto = DesempenhoService.formatarErros(List.of(
                new ErroQuestao("2024-1", 7, "Leia o texto."),
                new ErroQuestao(null, null, "Sem número.")));
        assertEquals("- 2024-1, questão 7: Leia o texto.\n- Prova: Sem número.", texto);
        assertEquals("", DesempenhoService.formatarErros(List.of()));
    }
}
