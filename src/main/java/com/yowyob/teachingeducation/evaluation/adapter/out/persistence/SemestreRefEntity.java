package com.yowyob.teachingeducation.evaluation.adapter.out.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("evaluation_semestre_ref")
record SemestreRefEntity(
        @Id UUID id,
        UUID institutionId,
        UUID programmeVersionId,
        UUID semestreId,
        String libelle,
        boolean cloture,
        Instant clotureLe,
        Instant modifieLe) {
}
