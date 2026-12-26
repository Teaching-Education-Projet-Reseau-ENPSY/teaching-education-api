package com.yowyob.teachingeducation.acces.application.port.in;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Progression de l'apprenant (RF-APP-02) et bibliothèque « Mes achats » (RF-APP-01). Appelé pendant
 * une requête HTTP : l'identifiant de l'utilisateur vient de l'appelant, pas d'un paramètre libre.
 */
public interface SuivreProgressionUseCase {

    /** Enregistre des éléments consommés, après contrôle du droit de lecture. Idempotent. */
    Mono<ProgressionUniteVue> consommer(String utilisateurId, String uniteId, Collection<Integer> elements);

    /** Téléchargement accepté et journalisé : la progression de l'unité passe à 100 %. */
    Mono<ProgressionUniteVue> telecharger(String utilisateurId, String uniteId, boolean accord);

    Mono<ProgressionUniteVue> progressionUnite(String utilisateurId, String uniteId);

    /** Un achat par paiement, avec sa progression pondérée par les prix. */
    Flux<AchatVue> mesAchats(String utilisateurId);

    /** @param progression entre 0 et 1 */
    record ProgressionUniteVue(String uniteId, int nombreElements, int elementsConsommes, boolean telechargee,
            BigDecimal progression) {
    }

    /** @param progression entre 0 et 1, moyenne pondérée par les prix de base des unités de l'achat */
    record AchatVue(String achatId, List<String> uniteIds, BigDecimal progression, Instant depuis) {
    }
}
