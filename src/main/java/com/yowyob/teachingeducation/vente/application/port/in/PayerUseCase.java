package com.yowyob.teachingeducation.vente.application.port.in;

import com.yowyob.teachingeducation.vente.domain.Commande;
import com.yowyob.teachingeducation.vente.domain.Operateur;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Paiement Mobile Money d'une commande (CU10). */
public interface PayerUseCase {

    /**
     * Demande le débit au prestataire. Idempotent : tant qu'un paiement de la commande est en cours,
     * le rejouer renvoie le même paiement sans nouvelle demande de débit.
     */
    Mono<PaiementDemande> payer(UUID commandeId, PayerCommande commande);

    /** Retour de l'apprenant : interroge le prestataire et applique le résultat (CU10 étape 6). */
    Mono<SuiviPaiement> verifier(UUID paiementId);

    Mono<SuiviPaiement> consulter(UUID paiementId);

    /** Administration de la plateforme : paiements en anomalie, à examiner (débit incohérent). */
    Mono<com.yowyob.teachingeducation.shared.web.PageReponse<Paiement>> paiementsEnAnomalie(
            com.yowyob.teachingeducation.shared.web.PageDemandee page);

    record PayerCommande(Operateur operateur, String numero) {
    }

    record PaiementDemande(Paiement paiement, boolean cree) {
    }

    record SuiviPaiement(Paiement paiement, Commande commande) {
    }
}
