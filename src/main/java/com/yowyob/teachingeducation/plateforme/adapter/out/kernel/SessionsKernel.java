package com.yowyob.teachingeducation.plateforme.adapter.out.kernel;

import com.yowyob.teachingeducation.kernel.AuthKernelClient;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.plateforme.application.port.out.SessionsKernelPort;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Tentative de révocation des sessions AUTH. L'endpoint exact n'est pas figé dans API_USAGE.md
 * (pas de POST /users/{id}/sessions explicite) : un échec est journalisé, la suspension locale
 * reste la barrière.
 */
@Component
class SessionsKernel implements SessionsKernelPort {

    private static final Logger JOURNAL = LoggerFactory.getLogger(SessionsKernel.class);

    private final AuthKernelClient auth;

    SessionsKernel(AuthKernelClient auth) {
        this.auth = auth;
    }

    @Override
    public Mono<Void> revoquerSessions(String utilisateurId) {
        return auth.post("/users/" + utilisateurId + "/revoke-sessions", Map.of(), KernelAppel.application())
                .then()
                .onErrorResume(e -> {
                    JOURNAL.warn("Révocation des sessions Kernel impossible pour {} : {}", utilisateurId, e.toString());
                    return Mono.empty();
                });
    }
}
