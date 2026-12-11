package com.yowyob.teachingeducation.vente.application.port.in;

import com.yowyob.teachingeducation.vente.domain.CoursVendable;
import com.yowyob.teachingeducation.vente.domain.ModeVente;
import com.yowyob.teachingeducation.vente.domain.OffreVendeur;
import com.yowyob.teachingeducation.vente.domain.UniteTarifee;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Offre d'un vendeur : prix des unités et du cours complet (CU35, RF-VTE-01). */
public interface GererOffreUseCase {

    /** Le vendeur du cours fixe ses prix ; chaque appel crée une nouvelle version de l'offre. */
    Mono<OffreVendeur> fixer(UUID coursId, FixerOffreCommande commande);

    /** Lecture publique (fiche du cours) : prix en vigueur et disponibilité à la vente. */
    Mono<OffrePublique> consulter(UUID coursId);

    record FixerOffreCommande(long prixComplet, List<UniteTarifee> unites, ModeVente modeVente,
            java.util.Set<UUID> apercus) {
    }

    /**
     * @param offre  dernière version de l'offre, ou nulle si le vendeur n'a pas encore fixé ses prix
     * @param enVente le cours est publié et chaque unité publiée a un prix
     */
    record OffrePublique(CoursVendable cours, OffreVendeur offre, boolean enVente) {
    }
}
