package com.yowyob.teachingeducation.evaluation.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Tentative d'un étudiant sur un quiz autocorrigé, calculée avec arithmétique rationnelle exacte.
 */
public record TentativeQuiz(
        UUID id,
        UUID institutionId,
        UUID evaluationId,
        String etudiantId,
        int numeroTentative,
        Map<UUID, Set<Integer>> reponses,
        BigDecimal scoreObtenu,
        BigDecimal scoreMax,
        BigDecimal noteSurBareme,
        Instant soumisLe) {

    public static TentativeQuiz autocorriger(
            Evaluation evaluation,
            String etudiantId,
            int numeroTentative,
            List<QuestionQuiz> questions,
            Map<UUID, Set<Integer>> reponsesEtudiant,
            Instant maintenant) {
        if (evaluation.type() != Evaluation.TypeEvaluation.QUIZ) {
            throw new EvaluationRegleException("EVALUATION_NON_QUIZ", "Cette évaluation n'est pas un quiz autocorrigé.");
        }
        if (questions == null || questions.isEmpty()) {
            throw new EvaluationRegleException("QUIZ_SANS_QUESTIONS", "Ce quiz ne contient aucune question.");
        }

        Rationnel obtenu = Rationnel.ZERO;
        Rationnel max = Rationnel.ZERO;

        for (QuestionQuiz q : questions) {
            Rationnel pts = Rationnel.de(q.points());
            max = max.additionner(pts);
            Set<Integer> choix = reponsesEtudiant == null ? Set.of() : reponsesEtudiant.getOrDefault(q.id(), Set.of());
            if (q.estReponseCorrecte(choix)) {
                obtenu = obtenu.additionner(pts);
            }
        }

        Rationnel surBareme = obtenu.diviser(max).multiplier(Rationnel.de(evaluation.bareme()));
        Map<UUID, Set<Integer>> copieReponses = reponsesEtudiant == null ? Map.of()
                : reponsesEtudiant.entrySet().stream()
                        .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, e -> Set.copyOf(e.getValue())));

        return new TentativeQuiz(
                UUID.randomUUID(),
                evaluation.institutionId(),
                evaluation.id(),
                etudiantId,
                numeroTentative,
                copieReponses,
                obtenu.arrondir(4),
                max.arrondir(4),
                surBareme.arrondir(4),
                maintenant);
    }
}
