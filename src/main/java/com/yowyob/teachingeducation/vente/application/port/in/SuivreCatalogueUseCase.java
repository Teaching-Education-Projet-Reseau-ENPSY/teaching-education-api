package com.yowyob.teachingeducation.vente.application.port.in;

import com.yowyob.teachingeducation.vente.domain.CoursVendable;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Projection locale du catalogue (M6), alimentée par ses événements. Hors requête HTTP. Les
 * événements sont idempotents : une version plus ancienne que celle connue est ignorée.
 */
public interface SuivreCatalogueUseCase {

    Mono<Void> coursPublie(CoursVendable cours);

    Mono<Void> coursRetire(UUID coursId, int version);

    /** Suppression d'un compte (comptes.compte.supprime) : effacer ses numéros Mobile Money. */
    Mono<Void> anonymiserAcheteur(String acheteurId);
}
