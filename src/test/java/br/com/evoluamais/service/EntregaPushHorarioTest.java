package br.com.evoluamais.service;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class EntregaPushHorarioTest {
    @Test void respeitaJanelaDeOitoAsVinteEUmaHoras() {
        assertFalse(EntregaPushService.horarioPermitido(LocalTime.of(7,59,59)));
        assertTrue(EntregaPushService.horarioPermitido(LocalTime.of(8,0)));
        assertTrue(EntregaPushService.horarioPermitido(LocalTime.of(20,59,59)));
        assertFalse(EntregaPushService.horarioPermitido(LocalTime.of(21,0)));
        assertFalse(EntregaPushService.horarioPermitido(LocalTime.MIDNIGHT));
    }
}
