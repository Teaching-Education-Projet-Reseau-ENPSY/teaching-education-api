package com.yowyob.teachingeducation.plateforme.adapter.out.kernel;

import com.yowyob.teachingeducation.kernel.AuthKernelClient;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.plateforme.application.port.out.SessionsKernelPort;
import java.util.Map;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Révocation des sessions AUTH. API_USAGE.md ne documente pas d'endpoint de révocation globale
 * ({@code POST /users/{id}/revoke-sessions} n'y figure pas ; le plus proche est
 * {@code POST /api/auth/logout} pour la session courante). Un échec est remonté à l'appelant, qui
 * journalise {@code REVOCATION_SESSIONS_ECHEC} ; la suspension locale reste la barrière.
 */
@Component
class SessionsKernel implements SessionsKernelPort {

    private final AuthKernelClient auth;

    SessionsKernel(AuthKernelClient auth) {
        this.auth = auth;
    }

    @Override
    public Mono<Void> revoquerSessions(String utilisateurId) {
        return auth.post("/users/" + utilisateurId + "/revoke-sessions", Map.of(), KernelAppel.application()).then();
    }
}
