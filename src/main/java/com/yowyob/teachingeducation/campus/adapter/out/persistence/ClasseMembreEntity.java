package com.yowyob.teachingeducation.campus.adapter.out.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("campus_classe_membre")
record ClasseMembreEntity(
        @Id UUID id,
        UUID institutionId,
        UUID classeId,
        String utilisateurId,
        String role,
        Instant creeLe) {
}
