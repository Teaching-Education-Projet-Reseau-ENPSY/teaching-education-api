package com.yowyob.teachingeducation.vente.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Ce qu'un apprenant détient déjà d'un cours par ses achats : l'ensemble X des unités et le
 * montant D déjà payé (modèle mathématique, chapitre 2). Calculé à partir de ses commandes payées.
 *
 * @param coursComplet l'apprenant a acheté le cours complet : les unités ajoutées plus tard au cours
 *                     lui sont acquises sans frais (règle 2.6)
 */
public record SituationAcheteur(String acheteurId, UUID coursId, Set<UUID> detenues, long dejaPaye,
        boolean coursComplet) {

    public SituationAcheteur {
        if (acheteurId == null || coursId == null) {
            throw new IllegalArgumentException("Acheteur et cours obligatoires.");
        }
        if (dejaPaye < 0) {
            throw new IllegalArgumentException("Le montant déjà payé ne peut pas être négatif.");
        }
        detenues = detenues == null ? Set.of() : Set.copyOf(detenues);
    }

    public static SituationAcheteur vierge(String acheteurId, UUID coursId) {
        return new SituationAcheteur(acheteurId, coursId, Set.of(), 0, false);
    }

    /**
     * Situation à utiliser pour le prix : après un achat du cours complet, toutes les unités
     * actuelles du cours sont détenues, y compris celles ajoutées depuis.
     */
    public SituationAcheteur pour(CoursVendable cours) {
        if (!coursComplet) {
            return this;
        }
        Set<UUID> toutes = new java.util.HashSet<>(detenues);
        toutes.addAll(cours.unites());
        return new SituationAcheteur(acheteurId, coursId, toutes, dejaPaye, true);
    }

    /**
     * Version des droits de l'apprenant sur ce cours (CU28 étape 2) : si elle change entre le devis
     * et la commande (achat concurrent), le prix doit être recalculé (exception 3c).
     */
    public String empreinte() {
        String texte = dejaPaye + "|" + coursComplet + "|" + detenues.stream().map(UUID::toString).sorted()
                .collect(Collectors.joining(","));
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(texte.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }
}
