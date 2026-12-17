package com.yowyob.teachingeducation.campus.adapter.out.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("campus_ue")
record UniteEnseignementEntity(
        @Id UUID id,
        UUID institutionId,
        UUID programmeId,
        String code,
        String intitule,
        int credits,
        Instant creeLe) {
}
