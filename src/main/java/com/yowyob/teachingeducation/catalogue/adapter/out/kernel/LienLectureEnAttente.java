package com.yowyob.teachingeducation.catalogue.adapter.out.kernel;

import com.yowyob.teachingeducation.catalogue.application.port.out.LienLecturePort;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * ADAPTATEUR PROVISOIRE : la façade « fichiers » du module plateforme (M9), seul point d'appel au
 * core FILE, n'existe pas encore. Il ne renvoie aucun lien ; l'aperçu d'un fichier est alors
 * renvoyé sans {@code lienLecture}.
 *
 * <p>À REMPLACER : injecter la façade de M9 et renvoyer {@code GET /api/files/{id}/signed-url}
 * (lien de 15 minutes au plus, RNF-07) — voir docs/CONVENTIONS.md §10.
 */
@Component
class LienLectureEnAttente implements LienLecturePort {

    @Override
    public Mono<String> lienSigne(String fichierId) {
        return Mono.empty();
    }
}
