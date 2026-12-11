package com.yowyob.teachingeducation.vente.application.port.out;

import com.yowyob.teachingeducation.vente.domain.EtatPaiement;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface PaiementRepositoryPort {

    /** {@code false} si un paiement porte déjà cette clé d'idempotence. */
    Mono<Boolean> inserer(Paiement paiement);

    Mono<Paiement> trouver(UUID paiementId, String acheteurId);

    /** Lecture interne, sans contrôle de l'acheteur. */
    Mono<Paiement> trouver(UUID paiementId);

    /** Paiement portant cette clé (un seul par commande). */
    Mono<Paiement> parCle(String cleIdempotence);

    Mono<Void> enregistrerSession(UUID paiementId, String sessionId);

    /**
     * Réserve la demande de débit (mise à jour conditionnelle) : {@code true} pour un seul appelant à
     * la fois. Un double clic ne déclenche donc qu'une demande. Une réservation plus ancienne que
     * {@code limite} est reprise : l'appelant précédent a échoué sans la rendre.
     */
    Mono<Boolean> reserverDemande(UUID paiementId, Instant maintenant, Instant limite);

    /** Rend la réservation après un échec de l'appel au prestataire, pour permettre un nouvel essai. */
    Mono<Void> libererDemande(UUID paiementId);

    /** La demande de débit a été acceptée par le prestataire. */
    Mono<Void> marquerDebitDemande(UUID paiementId, Instant le);

    /** Date de la dernière interrogation du prestataire (ordre de la file de rapprochement). */
    Mono<Void> marquerVerifie(UUID paiementId, Instant le);

    /** Transition conditionnelle : {@code true} seulement si le paiement était dans l'un des états attendus. */
    Mono<Boolean> changerEtat(Paiement nouveau, Set<EtatPaiement> attendus);

    /**
     * Paiements en cours créés avant {@code avant}, à rapprocher : ceux qui n'ont jamais été
     * vérifiés, puis les moins récemment vérifiés. Un paiement sans réponse ne bloque donc pas les
     * autres.
     */
    Flux<Paiement> aRapprocher(Instant avant, int lot);

    /** Paiements dans un état donné (administration : paiements en anomalie). */
    Flux<Paiement> parEtat(EtatPaiement etat, com.yowyob.teachingeducation.shared.web.PageDemandee page);

    Mono<Long> compterParEtat(EtatPaiement etat);
}
