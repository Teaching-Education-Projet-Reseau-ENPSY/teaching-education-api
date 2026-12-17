package com.yowyob.teachingeducation.evaluation.adapter.out.persistence;

import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("evaluation_ue_ref")
record UeRefEntity(
        @Id UUID id,
        UUID institutionId,
        UUID programmeVersionId,
        UUID semestreId,
        UUID ueId,
        String code,
        String libelle,
        int credits,
        int ordre) {
}
