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
        int nombreMaximalTentatives,
        Instant dateOuverture,
        Instant dateLimite,
        StatutEvaluation statut,
        String createurId,
        Instant creeLe) {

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
        if (nombreMaximalTentatives < 1) {
            throw new IllegalArgumentException("Le nombre maximal de tentatives doit être au moins 1.");
        }
        if (dateOuverture != null && dateLimite != null && dateOuverture.isAfter(dateLimite)) {
            throw new IllegalArgumentException("La date d'ouverture doit être antérieure ou égale à la date limite.");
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
            Integer nombreMaximalTentatives,
            Instant dateOuverture,
            Instant dateLimite,
            String createurId) {
        return new Evaluation(
                UUID.randomUUID(), institutionId, programmeVersionId, semestreId, ueId, matiereId,
                reglementId, reglementVersion,
                titre == null ? null : titre.trim(),
                type, bareme, coefficient, dateEvaluation, evaluationOrigineId,
                nombreMaximalTentatives == null ? 1 : nombreMaximalTentatives,
                dateOuverture, dateLimite,
                StatutEvaluation.BROUILLON, createurId, Instant.now());
    }

    public Evaluation marquerPubliee() {
        return new Evaluation(id, institutionId, programmeVersionId, semestreId, ueId, matiereId,
                reglementId, reglementVersion, titre, type, bareme, coefficient, dateEvaluation,
                evaluationOrigineId, nombreMaximalTentatives, dateOuverture, dateLimite,
                StatutEvaluation.PUBLIEE, createurId, creeLe);
    }

    public boolean estDansFenetre(Instant maintenant) {
        if (dateOuverture != null && maintenant.isBefore(dateOuverture)) {
            return false;
        }
        return dateLimite == null || !maintenant.isAfter(dateLimite);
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
