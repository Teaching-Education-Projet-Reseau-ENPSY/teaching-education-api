package com.yowyob.teachingeducation.acces.application.port.in;

import com.yowyob.teachingeducation.acces.domain.ContexteUtilisateur;
import com.yowyob.teachingeducation.acces.domain.DecisionLecture;
import reactor.core.publisher.Mono;

/** Règle unique « peut lire ? » : tout accès à un contenu payant ou privé passe par ici (RF-APP-01). */
public interface VerifierLectureUseCase {

    /** Erreur {@code UniteInconnueException} si l'unité n'existe pas. */
    Mono<DecisionLecture> verifier(ContexteUtilisateur contexte, String uniteId);
}
