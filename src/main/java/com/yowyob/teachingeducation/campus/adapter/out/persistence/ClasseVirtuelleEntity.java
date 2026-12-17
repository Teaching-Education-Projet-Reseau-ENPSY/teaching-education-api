package com.yowyob.teachingeducation.campus.adapter.out.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("campus_classe_virtuelle")
record ClasseVirtuelleEntity(
        @Id UUID id,
        UUID institutionId,
        String nom,
        String anneeAcademique,
        boolean archivee,
        UUID programmeId,
        UUID matiereId,
        Instant creeLe) {
}
