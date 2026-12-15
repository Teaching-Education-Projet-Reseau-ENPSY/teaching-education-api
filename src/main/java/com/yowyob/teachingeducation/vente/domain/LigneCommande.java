package com.yowyob.teachingeducation.vente.domain;

import java.util.Set;
import java.util.UUID;

/**
 * Unités d'un cours achetées dans une commande, au prix figé du devis.
 *
 * @param empreinteDroits version des droits de l'acheteur sur ce cours au moment du devis : si elle a
 *                        changé quand le paiement est confirmé (autre achat payé entre-temps), la
 *                        commande ne peut plus être honorée à ce prix (règle 3.3)
 */
public record LigneCommande(UUID id, UUID coursId, String vendeurId, Set<UUID> uniteIds, boolean coursComplet,
        long montant, String empreinteDroits) {

    public LigneCommande {
        if (id == null || coursId == null || vendeurId == null) {
            throw new IllegalArgumentException("Ligne de commande incomplète.");
        }
        if (montant < 0) {
            throw new IllegalArgumentException("Le montant d'une ligne ne peut pas être négatif.");
        }
        uniteIds = Set.copyOf(uniteIds);
    }

    public static LigneCommande depuis(LigneDevis l) {
        return new LigneCommande(UUID.randomUUID(), l.coursId(), l.vendeurId(), l.uniteIds(), l.coursComplet(),
                l.prix(), l.empreinteDroits());
    }
}
