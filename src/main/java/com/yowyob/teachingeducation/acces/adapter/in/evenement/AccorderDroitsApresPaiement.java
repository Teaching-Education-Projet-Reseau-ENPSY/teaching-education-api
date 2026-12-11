package com.yowyob.teachingeducation.acces.adapter.in.evenement;

import com.yowyob.teachingeducation.acces.application.port.in.AccorderDroitUseCase;
import com.yowyob.teachingeducation.acces.application.port.in.AccorderDroitUseCase.AccorderDroitCommande;
import com.yowyob.teachingeducation.acces.domain.OrigineDroit;
import com.yowyob.teachingeducation.acces.domain.TypeCible;
import com.yowyob.teachingeducation.shared.evenement.AbonneEvenement;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Paiement confirmé : un droit par unité achetée, ou un droit sur le cours si la ligne porte sur le
 * cours complet (les unités ajoutées plus tard sont alors acquises).
 */
@Component
class AccorderDroitsApresPaiement implements AbonneEvenement {

    private final AccorderDroitUseCase droits;

    AccorderDroitsApresPaiement(AccorderDroitUseCase droits) {
        this.droits = droits;
    }

    @Override
    public String nom() {
        return "acces.droits-apres-paiement";
    }

    @Override
    public Set<String> types() {
        return Set.of("vente.paiement.confirme");
    }

    @Override
    public Mono<Void> traiter(EvenementRecu evenement) {
        Paiement paiement = evenement.charge(Paiement.class);
        List<AccorderDroitCommande> commandes = new ArrayList<>();
        for (SousCommande sous : paiement.sousCommandes()) {
            if (sous.lignes() == null || sous.lignes().isEmpty()) {
                sous.unites().forEach(u -> commandes.add(commande(paiement, TypeCible.UNITE, u)));
                continue;
            }
            for (Ligne ligne : sous.lignes()) {
                if (Boolean.TRUE.equals(ligne.coursComplet())) {
                    commandes.add(commande(paiement, TypeCible.COURS, ligne.coursId()));
                } else {
                    ligne.uniteIds().forEach(u -> commandes.add(commande(paiement, TypeCible.UNITE, u)));
                }
            }
        }
        return Flux.fromIterable(commandes).concatMap(droits::accorder).then();
    }

    private static AccorderDroitCommande commande(Paiement paiement, TypeCible type, UUID cible) {
        return new AccorderDroitCommande(paiement.acheteurId(), type, cible.toString(), null,
                OrigineDroit.ACHAT, paiement.paiementId().toString(), null, null);
    }

    record Paiement(UUID paiementId, String acheteurId, List<SousCommande> sousCommandes) {
    }

    record SousCommande(List<UUID> unites, List<Ligne> lignes) {
    }

    record Ligne(UUID coursId, List<UUID> uniteIds, Boolean coursComplet) {
    }
}
