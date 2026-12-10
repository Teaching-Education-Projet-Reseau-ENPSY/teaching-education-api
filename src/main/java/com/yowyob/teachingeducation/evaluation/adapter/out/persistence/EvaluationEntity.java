package com.yowyob.teachingeducation.evaluation.adapter.out.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("evaluation_evaluation")
record EvaluationEntity(
        @Id UUID id,
        UUID institutionId,
        UUID programmeVersionId,
        UUID semestreId,
        UUID ueId,
        UUID matiereId,
        UUID reglementId,
        int reglementVersion,
        String titre,
        String type,
        BigDecimal bareme,
        BigDecimal coefficient,
        Instant dateEvaluation,
        UUID evaluationOrigineId,
        String statut,
        String createurId,
        Instant creeLe,
        int nombreMaximalTentatives,
        Instant dateOuverture,
        Instant dateLimite) {
}
