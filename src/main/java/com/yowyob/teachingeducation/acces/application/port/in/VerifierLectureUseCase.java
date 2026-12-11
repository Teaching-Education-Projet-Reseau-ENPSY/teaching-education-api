package com.yowyob.teachingeducation.acces.application.port.in;

import com.yowyob.teachingeducation.acces.domain.DecisionLecture;
import reactor.core.publisher.Mono;

/** Règle unique « peut lire ? » : tout accès à un contenu payant ou privé passe par ici (RF-APP-01). */
public interface VerifierLectureUseCase {

    /**
     * Pour l'utilisateur connecté (à appeler pendant une requête HTTP). Unité campus : l'en-tête
     * X-Institution-Id est exigé. 404 si l'unité n'existe pas ou appartient à une autre institution.
     */
    Mono<DecisionLecture> verifier(String uniteId);
}
