package com.yowyob.teachingeducation.catalogue.application.port.in;

import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CoursDetail;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Prévisualiser un cours sans le publier (TE-08-13) : l'auteur, un co-formateur ou un administrateur du
 * campus crée un lien de prévisualisation de la dernière version, valable {@link #DUREE_JOURS} jours,
 * qu'il peut partager. Le jeton n'est montré qu'une fois ; seule son empreinte est gardée.
 *
 * <p>Le lien montre TOUT le contenu de la version, unités payantes comprises, et rend un cours de
 * campus lisible hors du campus : l'écran de création doit le dire. L'équipe du cours liste les liens
 * en cours et peut en révoquer un avant son expiration ; les liens expirés sont supprimés.
 */
public interface PrevisualiserCoursUseCase {

    int DUREE_JOURS = 7;

    Mono<Previsualisation> creer(UUID coursId);

    /** Sans compte ; 404 si le jeton est inconnu, révoqué ou expiré. */
    Mono<Rendu> consulter(String jeton);

    /** Liens en cours du cours (sans leur jeton), les plus récents d'abord ; même équipe que {@link #creer}. */
    Flux<LienPrevisualisation> liens(UUID coursId);

    /** Révoque un lien avant son expiration ; 404 s'il n'existe pas, a expiré ou est d'un autre cours. */
    Mono<Void> revoquer(UUID coursId, UUID lienId);

    record Previsualisation(UUID id, String jeton, UUID coursId, int version, Instant expireLe) {
    }

    record LienPrevisualisation(UUID id, int version, String creePar, Instant creeLe, Instant expireLe) {
    }

    /** La version prévisualisée telle qu'elle est maintenant, et un lien de lecture par fichier. */
    record Rendu(CoursDetail detail, Map<UUID, String> liens, Instant expireLe) {
    }
}
