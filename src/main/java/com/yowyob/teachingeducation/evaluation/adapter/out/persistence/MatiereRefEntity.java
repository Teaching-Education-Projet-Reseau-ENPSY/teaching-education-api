package com.yowyob.teachingeducation.evaluation.adapter.out.persistence;

import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("evaluation_matiere_ref")
record MatiereRefEntity(
        @Id UUID id,
        UUID institutionId,
        UUID semestreId,
        UUID ueId,
        UUID matiereId,
        String code,
        String libelle,
        BigDecimal coefficient,
        int ordre) {
}
