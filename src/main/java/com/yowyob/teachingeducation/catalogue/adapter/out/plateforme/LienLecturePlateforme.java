package com.yowyob.teachingeducation.catalogue.adapter.out.plateforme;

import com.yowyob.teachingeducation.catalogue.application.port.out.LienLecturePort;
import com.yowyob.teachingeducation.plateforme.application.port.in.GererFichiersUseCase;
import com.yowyob.teachingeducation.plateforme.domain.LienSigne;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.time.Duration;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Lien de lecture d'un fichier PUBLIC de contenu, par la façade fichiers du module plateforme (M9,
 * seul point d'appel au core FILE). {@code fichierId} est l'identifiant du fichier rattaché côté M9
 * (UUID), pas l'identifiant Kernel. Seuls les fichiers rattachés comme publics sont ouvrables : un
 * fichier de campus référencé par erreur dans un aperçu public ne produit aucun lien.
 */
@Component
class LienLecturePlateforme implements LienLecturePort {

    private final GererFichiersUseCase fichiers;

    LienLecturePlateforme(GererFichiersUseCase fichiers) {
        this.fichiers = fichiers;
    }

    @Override
    public Mono<String> lienSigne(String fichierId) {
        return Mono.defer(() -> {
            UUID id;
            try {
                id = UUID.fromString(fichierId);
            } catch (IllegalArgumentException e) {
                return Mono.<String>empty(); // identifiant qui n'est pas celui d'un fichier M9
            }
            return fichiers.ouvrirPublicApresControle(id, LienSigne.DUREE_MAX)
                    .map(LienSigne::url)
                    .onErrorResume(Erreurs.RessourceIntrouvable.class, e -> Mono.empty());
        });
    }
}
