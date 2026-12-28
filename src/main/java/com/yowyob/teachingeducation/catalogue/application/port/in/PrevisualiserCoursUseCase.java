package com.yowyob.teachingeducation.catalogue.application.port.in;

import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CoursDetail;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Prévisualiser un cours sans le publier (TE-08-13) : l'auteur, un co-formateur ou un administrateur du
 * campus crée un lien de prévisualisation de la dernière version, valable {@link #DUREE_JOURS} jours,
 * qu'il peut partager. Le jeton n'est montré qu'une fois ; seule son empreinte est gardée.
 */
public interface PrevisualiserCoursUseCase {

    int DUREE_JOURS = 7;

    Mono<Previsualisation> creer(UUID coursId);

    /** Sans compte ; 404 si le jeton est inconnu ou expiré. */
    Mono<Rendu> consulter(String jeton);

    record Previsualisation(String jeton, UUID coursId, int version, Instant expireLe) {
    }

    /** La version prévisualisée telle qu'elle est maintenant, et un lien de lecture par fichier. */
    record Rendu(CoursDetail detail, Map<UUID, String> liens, Instant expireLe) {
    }
}
