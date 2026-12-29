package com.yowyob.teachingeducation.vente.application.port.out;

import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.vente.domain.EtatPaiement;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Table {@code vente_paiement_sequestre} : un paiement par commande. */
public interface PaiementRepositoryPort {

    /**
     * Enregistre une préparation : crée le paiement de la commande, ou remplace une préparation
     * précédente ou une tentative abandonnée. {@code false} si le paiement de la commande est déjà
     * soumis ou tenu : on ne remplace jamais des parts figées.
     */
    Mono<Boolean> preparer(Paiement paiement);

    Mono<Paiement> trouver(UUID paiementId, String acheteurId);

    /** Lecture interne, sans contrôle de l'acheteur. */
    Mono<Paiement> trouver(UUID paiementId);

    Mono<Paiement> parCommande(UUID commandeId);

    /** Transition conditionnelle : {@code true} seulement si le paiement était dans l'un des états attendus. */
    Mono<Boolean> changerEtat(Paiement nouveau, Set<EtatPaiement> attendus);

    default Mono<Boolean> changerEtat(Paiement nouveau, EtatPaiement attendu) {
        return changerEtat(nouveau, Set.of(attendu));
    }

    /** Date du dernier passage de la tâche de rattrapage (ordre de sa file). */
    Mono<Void> marquerVerifie(UUID paiementId, Instant le);

    /**
     * Paiements à reprendre : soumis (EN_COURS) depuis avant {@code soumisAvant} et dont la commande
     * n'a pas dépassé son expiration ({@code maintenant}) ; tenus, en libération ou en remboursement
     * depuis avant {@code decideAvant} (toujours : l'argent est bloqué). Les jamais vérifiés d'abord,
     * puis les moins récemment vérifiés : un séquestre qui ne répond pas ne bloque pas les autres.
     */
    Flux<Paiement> aRattraper(Instant soumisAvant, Instant decideAvant, Instant maintenant, int lot);

    /** Administration : paiements dans un état donné. */
    Flux<Paiement> parEtat(EtatPaiement etat, PageDemandee page);

    Mono<Long> compterParEtat(EtatPaiement etat);
}
