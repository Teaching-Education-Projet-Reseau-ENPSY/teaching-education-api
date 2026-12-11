package com.yowyob.teachingeducation.vente.application.service;

import com.yowyob.teachingeducation.vente.application.port.in.SuivreCatalogueUseCase;
import com.yowyob.teachingeducation.vente.application.port.out.AnonymisationRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.CatalogueVenteRepositoryPort;
import com.yowyob.teachingeducation.vente.domain.CoursVendable;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class CatalogueVenteService implements SuivreCatalogueUseCase {

    private final CatalogueVenteRepositoryPort catalogue;
    private final AnonymisationRepositoryPort anonymisation;

    public CatalogueVenteService(CatalogueVenteRepositoryPort catalogue, AnonymisationRepositoryPort anonymisation) {
        this.catalogue = catalogue;
        this.anonymisation = anonymisation;
    }

    @Override
    public Mono<Void> coursPublie(CoursVendable cours) {
        return catalogue.enregistrerCours(cours);
    }

    /** Enregistré même si le cours est encore inconnu : une publication plus ancienne arrivée ensuite reste retirée. */
    @Override
    public Mono<Void> coursRetire(UUID coursId, int version) {
        return catalogue.retirerCours(coursId, version);
    }

    /**
     * Compte supprimé : commandes, factures et avoirs sont conservés (obligation comptable) sous un
     * alias anonyme ; numéros, devis et réservations sont effacés. Tant qu'une commande attend son
     * paiement, un débit peut encore arriver : l'anonymisation échoue alors et le relais des
     * événements la représente plus tard.
     */
    @Override
    public Mono<Void> anonymiserAcheteur(String acheteurId) {
        return anonymisation.reglementEnCours(acheteurId)
                .flatMap(enCours -> enCours
                        ? Mono.error(new IllegalStateException(
                                "Un paiement de l'acheteur est en cours : anonymisation reportée."))
                        : anonymisation.anonymiser(acheteurId, "anonyme-" + UUID.randomUUID()));
    }
}
