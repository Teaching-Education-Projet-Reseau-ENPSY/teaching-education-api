package com.yowyob.teachingeducation.vente.domain;

import java.util.List;

/** Part d'une commande qui revient à un vendeur (CU28, 3a : une sous-commande par vendeur). */
public record SousCommande(String vendeurId, long montant, List<LigneCommande> lignes) {

    public SousCommande {
        lignes = List.copyOf(lignes);
    }
}
