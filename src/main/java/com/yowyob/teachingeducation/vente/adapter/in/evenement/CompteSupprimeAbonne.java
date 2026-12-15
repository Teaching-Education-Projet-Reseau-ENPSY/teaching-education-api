package com.yowyob.teachingeducation.vente.adapter.in.evenement;

import com.yowyob.teachingeducation.shared.evenement.AbonneEvenement;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import com.yowyob.teachingeducation.vente.application.port.in.SuivreCatalogueUseCase;
import java.util.Set;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * {@code comptes.compte.supprime} (M2) : les commandes et factures sont conservées sans données
 * personnelles ; les numéros Mobile Money et les devis de l'utilisateur sont effacés.
 */
@Component
class CompteSupprimeAbonne implements AbonneEvenement {

    private final SuivreCatalogueUseCase vente;

    CompteSupprimeAbonne(SuivreCatalogueUseCase vente) {
        this.vente = vente;
    }

    @Override
    public String nom() {
        return "vente.anonymisation-compte";
    }

    @Override
    public Set<String> types() {
        return Set.of("comptes.compte.supprime");
    }

    @Override
    public Mono<Void> traiter(EvenementRecu evenement) {
        return vente.anonymiserAcheteur(evenement.charge(CompteSupprime.class).utilisateurId());
    }

    record CompteSupprime(String utilisateurId) {
    }
}
