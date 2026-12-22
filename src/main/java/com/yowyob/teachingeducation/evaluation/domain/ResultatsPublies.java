package com.yowyob.teachingeducation.evaluation.domain;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Charge de l'événement {@code evaluation.resultats.publies} (docs/evenements.md) : résultats définitifs
 * d'un étudiant sur un semestre clôturé, lus par M6 pour le certificat de réussite. On n'y ajoute que des
 * champs, jamais on n'en retire.
 */
public record ResultatsPublies(
        UUID institutionId,
        String etudiantId,
        UUID programmeVersionId,
        UUID semestreId,
        BigDecimal moyenne,
        int creditsAcquis,
        boolean valide) {

    public static final String TYPE = "evaluation.resultats.publies";

    public static ResultatsPublies de(CalculateurMoyennes.ResultatSemestre r) {
        return new ResultatsPublies(r.institutionId(), r.etudiantId(), r.programmeVersionId(), r.semestreId(),
                r.moyenneSemestre(), r.creditsAcquis(), estValide(r));
    }

    /** Toutes les UE évaluées et validées. */
    public static boolean estValide(CalculateurMoyennes.ResultatSemestre r) {
        return !r.ues().isEmpty() && r.ues().stream().allMatch(u -> !u.nonEvaluee() && u.validee());
    }
}
