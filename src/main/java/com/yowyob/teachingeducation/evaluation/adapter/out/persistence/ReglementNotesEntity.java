package com.yowyob.teachingeducation.evaluation.adapter.out.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("evaluation_reglement_notes")
record ReglementNotesEntity(
        @Id UUID id,
        UUID institutionId,
        UUID programmeVersionId,
        int version,
        BigDecimal seuilValidation,
        boolean compensationAutorisee,
        String regleRattrapage,
        boolean absenceNonJustifieeVautZero,
        String creePar,
        Instant creeLe) {
}
