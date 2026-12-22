package com.yowyob.teachingeducation.evaluation.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Question QCM d'un quiz autocorrigé.
 */
public record QuestionQuiz(
        UUID id,
        UUID institutionId,
        UUID evaluationId,
        int ordre,
        String enonce,
        List<String> options,
        Set<Integer> reponsesCorrectes,
        BigDecimal points) {

    public QuestionQuiz {
        if (id == null || institutionId == null || evaluationId == null) {
            throw new IllegalArgumentException("Identifiants de question obligatoires.");
        }
        if (enonce == null || enonce.isBlank()) {
            throw new IllegalArgumentException("L'énoncé de la question est obligatoire.");
        }
        if (options == null || options.size() < 2) {
            throw new IllegalArgumentException("Une question de quiz doit proposer au moins deux options.");
        }
        if (reponsesCorrectes == null || reponsesCorrectes.isEmpty()) {
            throw new IllegalArgumentException("Une question de quiz doit avoir au moins une bonne réponse.");
        }
        for (Integer idx : reponsesCorrectes) {
            if (idx == null || idx < 0 || idx >= options.size()) {
                throw new IllegalArgumentException("Indice de réponse correcte hors limites.");
            }
        }
        if (points == null || points.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Le nombre de points doit être strictement positif.");
        }
        options = List.copyOf(options);
        reponsesCorrectes = Set.copyOf(reponsesCorrectes);
    }

    public boolean estReponseCorrecte(Set<Integer> choixEtudiant) {
        if (choixEtudiant == null) {
            return false;
        }
        return reponsesCorrectes.equals(Set.copyOf(choixEtudiant));
    }
}
