package com.yowyob.teachingeducation.campus.domain;

import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record Inscription(
        UUID id,
        UUID institutionId,
        String etudiantId,
        UUID programmeId,
        LocalDate dateInscription,
        EtatInscription etat,
        Instant creeLe) {

    public Inscription {
        if (id == null || institutionId == null || programmeId == null || dateInscription == null || etat == null || creeLe == null) {
            throw new IllegalArgumentException("Identifiant, institution, programme, date et état sont obligatoires.");
        }
        if (etudiantId == null || etudiantId.isBlank() || etudiantId.length() > 64) {
            throw new IllegalArgumentException("L'identifiant étudiant Kernel est obligatoire (max 64 caractères).");
        }
    }

    public static Inscription nouvelle(UUID institutionId, String etudiantId, UUID programmeId) {
        return new Inscription(
                UUID.randomUUID(),
                institutionId,
                etudiantId == null ? null : etudiantId.trim(),
                programmeId,
                LocalDate.now(),
                EtatInscription.ACTIVE,
                Instant.now());
    }

    public Inscription reinscrire() {
        if (this.etat != EtatInscription.ANNULEE) {
            throw new Erreurs.Conflit("INSCRIPTION_EXISTANTE", "Cet étudiant est déjà inscrit à ce programme.");
        }
        return new Inscription(id, institutionId, etudiantId, programmeId, LocalDate.now(), EtatInscription.ACTIVE, creeLe);
    }

    public Inscription changerEtat(EtatInscription nouvelEtat) {
        if (nouvelEtat == null) {
            throw new IllegalArgumentException("Le nouvel état est obligatoire.");
        }
        if (this.etat == nouvelEtat) {
            throw new Erreurs.RegleMetier(
                    "TRANSITION_INSCRIPTION_INVALIDE",
                    "L'inscription est déjà à l'état " + nouvelEtat.name() + ".");
        }
        boolean autorisee = switch (this.etat) {
            case ACTIVE -> nouvelEtat == EtatInscription.SUSPENDUE || nouvelEtat == EtatInscription.ANNULEE;
            case SUSPENDUE -> nouvelEtat == EtatInscription.ACTIVE || nouvelEtat == EtatInscription.ANNULEE;
            case ANNULEE -> false;
        };
        if (!autorisee) {
            throw new Erreurs.RegleMetier(
                    "TRANSITION_INSCRIPTION_INVALIDE",
                    "Transition interdite de " + this.etat.name() + " vers " + nouvelEtat.name() + ".");
        }
        return new Inscription(id, institutionId, etudiantId, programmeId, dateInscription, nouvelEtat, creeLe);
    }
}