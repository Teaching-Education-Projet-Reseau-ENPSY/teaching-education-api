package com.yowyob.teachingeducation.evaluation.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Évaluation d'une matière (contrôle continu, examen, rattrapage, quiz autocorrigé, devoir noté).
 */
public record Evaluation(
        UUID id,
        UUID institutionId,
        UUID programmeVersionId,
        UUID semestreId,
        UUID ueId,
        UUID matiereId,
        UUID reglementId,
        int reglementVersion,
        String titre,
        TypeEvaluation type,
        BigDecimal bareme,
        BigDecimal coefficient,
        Instant dateEvaluation,
        UUID evaluationOrigineId,
        StatutEvaluation statut,
        String createurId,
        Instant creeLe,
        int nombreMaximalTentatives,
        Instant dateOuverture,
        Instant dateLimite) {

    public static final int TITRE_MAX = 150;

    public Evaluation {
        if (id == null || institutionId == null || programmeVersionId == null || semestreId == null
                || ueId == null || matiereId == null || type == null || dateEvaluation == null
                || statut == null || createurId == null || creeLe == null) {
            throw new IllegalArgumentException("Les champs obligatoires de l'évaluation doivent être renseignés.");
        }
        if (titre == null || titre.isBlank() || titre.length() > TITRE_MAX) {
            throw new IllegalArgumentException("Le titre de l'évaluation est obligatoire (max " + TITRE_MAX + " caractères).");
        }
        if (bareme == null || bareme.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Le barème doit être strictement positif.");
        }
        if (coefficient == null || coefficient.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Le coefficient de l'évaluation doit être strictement positif.");
        }
        if (type == TypeEvaluation.RATTRAPAGE && evaluationOrigineId == null) {
            throw new IllegalArgumentException("Une évaluation de rattrapage doit référencer l'évaluation d'origine.");
        }
    }

    public static Evaluation nouvelle(
            UUID institutionId,
            UUID programmeVersionId,
            UUID semestreId,
            UUID ueId,
            UUID matiereId,
            UUID reglementId,
            int reglementVersion,
            String titre,
            TypeEvaluation type,
            BigDecimal bareme,
            BigDecimal coefficient,
            Instant dateEvaluation,
            UUID evaluationOrigineId,
            String createurId) {
        return new Evaluation(
                UUID.randomUUID(), institutionId, programmeVersionId, semestreId, ueId, matiereId,
                reglementId, reglementVersion,
                titre == null ? null : titre.trim(),
                type, bareme, coefficient, dateEvaluation, evaluationOrigineId,
                StatutEvaluation.BROUILLON, createurId, Instant.now(),
                1, null, null);
    }

    public Evaluation marquerPubliee() {
        return new Evaluation(id, institutionId, programmeVersionId, semestreId, ueId, matiereId,
                reglementId, reglementVersion, titre, type, bareme, coefficient, dateEvaluation,
                evaluationOrigineId, StatutEvaluation.PUBLIEE, createurId, creeLe,
                this.nombreMaximalTentatives, this.dateOuverture, this.dateLimite);
    }

    /** Vérifie si une nouvelle tentative est autorisée pour un quiz (RATTRAPAGE non concerné) */
    public boolean nouvelleTentativeAutorisee(Instant maintenant) {
        if (this.type == TypeEvaluation.QUIZ) {
            if (this.nombreMaximalTentatives <= 0) {
                return true;
            }
            // Compter le nombre de notes publiées pour cet étudiant et cette évaluation
            // Cette logique sera implémentée dans le service
            return true; // simplified for now
        }
        // Pour CONTROLE_CONTINU et EXAMEN, ne jamais remplacer une note publiée
        return false;
    }

    /** Vérifie si la soumission est dans la fenêtre d'ouverture */
    public boolean estDansFenetreDeSoumission(Instant maintenant) {
        if (this.dateOuverture == null || this.dateLimite == null) {
            return true; // fenêtre non définie = autorisé
        }
        return !maintenant.isBefore(this.dateOuverture) && !maintenant.isAfter(this.dateLimite);
    }

    public enum TypeEvaluation {
        CONTROLE_CONTINU,
        EXAMEN,
        RATTRAPAGE,
        QUIZ,
        DEVOIR_NOTE
    }

    public enum StatutEvaluation {
        BROUILLON,
        PUBLIEE,
        CLOTUREE
    }
}
