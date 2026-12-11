package com.yowyob.teachingeducation.evaluation.adapter.out.persistence;

import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("evaluation_quiz_question")
record QuizQuestionEntity(
        @Id UUID id,
        UUID institutionId,
        UUID evaluationId,
        int ordre,
        String enonce,
        String optionsJson,
        String reponsesCorrectesJson,
        BigDecimal points) {
}
