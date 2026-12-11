package com.yowyob.teachingeducation.vente.application.service;

import com.yowyob.teachingeducation.vente.application.port.in.SuivreCatalogueUseCase;
import com.yowyob.teachingeducation.vente.application.port.out.CatalogueVenteRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.DevisRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.PaiementRepositoryPort;
import com.yowyob.teachingeducation.vente.domain.CoursVendable;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class CatalogueVenteService implements SuivreCatalogueUseCase {

    private final CatalogueVenteRepositoryPort catalogue;
    private final PaiementRepositoryPort paiements;
    private final DevisRepositoryPort devis;

    public CatalogueVenteService(CatalogueVenteRepositoryPort catalogue, PaiementRepositoryPort paiements,
            DevisRepositoryPort devis) {
        this.catalogue = catalogue;
        this.paiements = paiements;
        this.devis = devis;
    }

    @Override
    public Mono<Void> coursPublie(CoursVendable cours) {
        return catalogue.enregistrerCours(cours);
    }

    @Override
    public Mono<Void> coursRetire(UUID coursId, int version) {
        return catalogue.retirerCours(coursId, version);
    }

    /** Commandes et factures sont conservées (obligation comptable) ; les numéros de téléphone sont effacés. */
    @Override
    public Mono<Void> anonymiserAcheteur(String acheteurId) {
        return paiements.effacerNumeros(acheteurId).then(devis.supprimerDe(acheteurId));
    }
}
