package com.yowyob.teachingeducation.comptes.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Consentement daté d'un compte public à une version d'un document (CU01 étape 5, CU02). Un
 * consentement n'est jamais modifié ni supprimé : l'historique est en ajout seul, et il n'en existe
 * qu'un par utilisateur, document et version.
 */
public record Consentement(UUID id, String utilisateurId, DocumentConsentement document, String version,
        Instant accepteLe) {

    public static final int VERSION_MAX = 20;
    public static final int UTILISATEUR_MAX = 64;

    public Consentement {
        if (id == null || document == null || accepteLe == null) {
            throw new IllegalArgumentException("Identifiant, document et date sont obligatoires.");
        }
        if (utilisateurId == null || utilisateurId.isBlank() || utilisateurId.length() > UTILISATEUR_MAX) {
            throw new IllegalArgumentException("L'utilisateur est obligatoire (identifiant Kernel).");
        }
        verifierVersion(version);
    }

    public static Consentement nouveau(String utilisateurId, DocumentConsentement document, String version) {
        return new Consentement(UUID.randomUUID(), utilisateurId, document, version, Horodatage.maintenant());
    }

    static void verifierVersion(String version) {
        if (version == null || version.isBlank() || version.length() > VERSION_MAX) {
            throw new IllegalArgumentException("La version est obligatoire et fait au plus " + VERSION_MAX + " caractères.");
        }
    }
}
