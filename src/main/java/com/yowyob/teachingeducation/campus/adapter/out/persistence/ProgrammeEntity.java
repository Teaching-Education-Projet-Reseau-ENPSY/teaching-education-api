package com.yowyob.teachingeducation.campus.adapter.out.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("campus_programme")
record ProgrammeEntity(
        @Id UUID id,
        UUID institutionId,
        UUID programmeOrigineId,
        String intitule,
        String annee,
        int version,
        String etat,
        Instant creeLe) {
}