package com.yowyob.teachingeducation.evaluation.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Représentation dans le domaine évaluation de la structure académique d'un semestre (UE, crédits,
 * matières et coefficients).
 */
public record StructureSemestre(
        UUID institutionId,
        UUID programmeVersionId,
        UUID semestreId,
        String libelle,
        boolean cloture,
        Instant clotureLe,
        List<UniteEnseignement> ues) {

    public StructureSemestre {
        if (institutionId == null || programmeVersionId == null || semestreId == null) {
            throw new IllegalArgumentException("Les identifiants de structure semestre sont obligatoires.");
        }
        if (libelle == null || libelle.isBlank()) {
            throw new IllegalArgumentException("Le libellé du semestre est obligatoire.");
        }
        ues = ues == null ? List.of() : List.copyOf(ues);
    }

    public record UniteEnseignement(
            UUID ueId,
            String code,
            String libelle,
            int credits,
            List<MatiereAcademique> matieres) {

        public UniteEnseignement {
            if (ueId == null || code == null || code.isBlank() || libelle == null || libelle.isBlank()) {
                throw new IllegalArgumentException("Les informations d'UE sont obligatoires.");
            }
            if (credits <= 0) {
                throw new IllegalArgumentException("Les crédits d'une UE doivent être positifs.");
            }
            matieres = matieres == null ? List.of() : List.copyOf(matieres);
        }
    }

    public record MatiereAcademique(
            UUID matiereId,
            String code,
            String libelle,
            BigDecimal coefficient) {

        public MatiereAcademique {
            if (matiereId == null || code == null || code.isBlank() || libelle == null || libelle.isBlank()) {
                throw new IllegalArgumentException("Les informations de matière sont obligatoires.");
            }
            if (coefficient == null || coefficient.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Le coefficient d'une matière doit être positif.");
            }
        }
    }
}
