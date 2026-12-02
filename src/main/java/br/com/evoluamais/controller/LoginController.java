package br.com.evoluamais.controller;

import br.com.evoluamais.model.Estudante;
import br.com.evoluamais.repository.EstudanteRepository;
import br.com.evoluamais.service.LimiteTentativasLogin;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/login")
public class LoginController {

    private final EstudanteRepository estudanteRepository;
    /** 5 falhas por e-mail ou 200 por IP bloqueiam novas tentativas por 15 minutos. */
    private final LimiteTentativasLogin limite =
            new LimiteTentativasLogin(5, 200, Duration.ofMinutes(15));

    public LoginController() {
        this.estudanteRepository =
                new EstudanteRepository();
    }

    @PostMapping
    public Map<String, Object> login(
            @RequestParam String email,
            @RequestParam String senha,
            HttpServletRequest request) {

        String ip = request.getRemoteAddr();
        long bloqueio = limite.segundosBloqueado(email, ip, Instant.now());
        if (bloqueio > 0) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Muitas tentativas de login. Tente novamente em "
                            + Math.max(1, (bloqueio + 59) / 60) + " minuto(s).");
        }

        Estudante estudante =
                estudanteRepository.fazerLogin(
                        email,
                        senha
                );

        Map<String, Object> resposta =
                new HashMap<>();

        if (estudante == null) {

            limite.registrarFalha(email, ip, Instant.now());
            resposta.put("sucesso", false);
            resposta.put(
                    "mensagem",
                    "E-mail ou senha inválidos."
            );

            return resposta;
        }

        limite.registrarSucesso(email);
        HttpSession session = request.getSession();
        request.changeSessionId();
        session.setAttribute("idEstudante", estudante.getIdEstudante());
        session.setAttribute("nomeEstudante", estudante.getUsuario().getNome());
        resposta.put("sucesso", true);
        resposta.put(
                "idEstudante",
                estudante.getIdEstudante()
        );

        resposta.put(
                "nome",
                estudante.getUsuario().getNome()
        );

        resposta.put(
                "email",
                estudante.getUsuario().getEmail()
        );

        return resposta;
    }

    @PostMapping("/sair")
    public Map<String, Boolean> sair(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
        return Map.of("sucesso", true);
    }
}
