package com.yowyob.teachingeducation.vente.application.port.out;

import com.yowyob.teachingeducation.vente.domain.Paiement;
import com.yowyob.teachingeducation.vente.domain.ResultatPrestataire;
import reactor.core.publisher.Mono;

/**
 * Prestataire Mobile Money. Implémenté par le core PAYMENT du Kernel ({@code teaching.vente.mode-paiement=KERNEL})
 * ou par un prestataire simulé pour le développement et la démonstration ({@code simule}).
 */
public interface PrestatairePaiementPort {

    /**
     * Crée la session de paiement chez le prestataire, avec la clé d'idempotence du paiement.
     * L'appelant ENREGISTRE l'identifiant renvoyé avant de demander le débit : si la réponse du
     * débit se perd, la session reste connue et le rapprochement retrouve le paiement.
     *
     * @return identifiant de la session chez le prestataire
     */
    Mono<String> creerSession(Paiement paiement, String libelle);

    /** Déclenche la demande de débit sur le téléphone de l'apprenant, pour une session créée. */
    Mono<Void> demanderDebit(Paiement paiement);

    /** État du paiement chez le prestataire (au retour de l'apprenant et au rapprochement). */
    Mono<ResultatPrestataire> consulter(Paiement paiement);
}
