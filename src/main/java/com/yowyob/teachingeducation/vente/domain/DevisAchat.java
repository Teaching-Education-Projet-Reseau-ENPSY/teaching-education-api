package com.yowyob.teachingeducation.vente.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Devis d'un panier (CU28 étape 2) : une ligne par cours, prix garanti pendant
 * {@code prixGaranti} (15 minutes, décision D3).
 */
public record DevisAchat(UUID id, String acheteurId, List<LigneDevis> lignes, Instant creeLe, Instant expireLe) {

    public DevisAchat {
        if (id == null || acheteurId == null || creeLe == null || expireLe == null) {
            throw new IllegalArgumentException("Devis incomplet.");
        }
        lignes = List.copyOf(lignes);
        if (lignes.isEmpty()) {
            throw new IllegalArgumentException("Un devis porte au moins un article.");
        }
        Set<UUID> cours = new HashSet<>();
        for (LigneDevis l : lignes) {
            if (!cours.add(l.coursId())) {
                throw new IllegalArgumentException("Un cours n'apparaît qu'une fois dans un devis.");
            }
        }
    }

    public static DevisAchat nouveau(String acheteurId, List<LigneDevis> lignes, Instant maintenant,
            Duration prixGaranti) {
        Commande.exigerUnSeulVendeur(lignes.stream().map(LigneDevis::vendeurId).toList());
        return new DevisAchat(UUID.randomUUID(), acheteurId, lignes, maintenant, maintenant.plus(prixGaranti));
    }

    public long total() {
        return lignes.stream().mapToLong(LigneDevis::prix).sum();
    }

    public boolean estExpire(Instant maintenant) {
        return !maintenant.isBefore(expireLe);
    }
}
