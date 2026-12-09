package com.yowyob.teachingeducation.evaluation.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Dépôt d'un étudiant pour un devoir (RF-EVA-01, CU20, CU21).
 */
public record DepotDevoir(
        UUID id,
        UUID institutionId,
        UUID devoirId,
        String etudiantId,
        int numeroTentative,
        boolean estCourant,
        boolean estEnRetard,
        String accuseReception,
        String contenuTexte,
        String fichierId,
        String nomFichier,
        String typeFichier,
        Long tailleOctets,
        Instant deposeLe,
        String commentaireCorrection,
        String corrigePar,
        Instant corrigeLe) {

    public DepotDevoir {
        if (id == null || institutionId == null || devoirId == null || etudiantId == null
                || accuseReception == null || deposeLe == null) {
            throw new IllegalArgumentException("Les champs obligatoires du dépôt doivent être renseignés.");
        }
        if (numeroTentative < 1) {
            throw new IllegalArgumentException("Le numéro de tentative doit être positif.");
        }
        boolean aTexte = contenuTexte != null && !contenuTexte.isBlank();
        boolean aFichier = fichierId != null && !fichierId.isBlank();
        if (!aTexte && !aFichier) {
            throw new IllegalArgumentException("Un dépôt doit contenir un texte ou un fichier.");
        }
    }

    public static DepotDevoir nouveau(Devoir devoir, String etudiantId, int numeroTentative,
            String contenuTexte, String fichierId, String nomFichier, String typeFichier, Long tailleOctets,
            Instant maintenant) {
        devoir.verifierDepotAutorise(typeFichier, tailleOctets);
        UUID id = UUID.randomUUID();
        boolean enRetard = maintenant.isAfter(devoir.dateLimite());
        String accuse = "ACC-" + id.toString().substring(0, 8).toUpperCase() + "-T" + numeroTentative;
        return new DepotDevoir(id, devoir.institutionId(), devoir.id(), etudiantId, numeroTentative,
                true, enRetard, accuse,
                contenuTexte == null ? null : contenuTexte.trim(),
                fichierId == null ? null : fichierId.trim(),
                nomFichier == null ? null : nomFichier.trim(),
                typeFichier == null ? null : typeFichier.trim(),
                tailleOctets, maintenant, null, null, null);
    }

    public DepotDevoir marquerRemplace() {
        return new DepotDevoir(id, institutionId, devoirId, etudiantId, numeroTentative, false, estEnRetard,
                accuseReception, contenuTexte, fichierId, nomFichier, typeFichier, tailleOctets, deposeLe,
                commentaireCorrection, corrigePar, corrigeLe);
    }

    public DepotDevoir corriger(String commentaire, String auteurId, Instant maintenant) {
        if (commentaire == null || commentaire.isBlank()) {
            throw new IllegalArgumentException("Le commentaire de correction est obligatoire.");
        }
        return new DepotDevoir(id, institutionId, devoirId, etudiantId, numeroTentative, estCourant, estEnRetard,
                accuseReception, contenuTexte, fichierId, nomFichier, typeFichier, tailleOctets, deposeLe,
                commentaire.trim(), auteurId, maintenant);
    }
}
