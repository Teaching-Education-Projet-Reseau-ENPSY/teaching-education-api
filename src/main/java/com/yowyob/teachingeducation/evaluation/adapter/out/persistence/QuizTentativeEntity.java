package com.yowyob.teachingeducation.evaluation.adapter.out.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("evaluation_quiz_tentative")
record QuizTentativeEntity(
        @Id UUID id,
        UUID institutionId,
        UUID evaluationId,
        String etudiantId,
        int numeroTentative,
        String reponsesJson,
        BigDecimal scoreObtenu,
        BigDecimal scoreMax,
        BigDecimal noteSurBareme,
        Instant soumisLe) {
}
