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
     * Crée la session de paiement et déclenche la demande de débit sur le téléphone de l'apprenant.
     * La clé d'idempotence du paiement est transmise : rejouer l'appel ne crée pas un second débit.
     *
     * @return identifiant de la session chez le prestataire
     */
    Mono<String> demanderDebit(Paiement paiement, String libelle);

    /** État du paiement chez le prestataire (au retour de l'apprenant et au rapprochement). */
    Mono<ResultatPrestataire> consulter(Paiement paiement);
}
