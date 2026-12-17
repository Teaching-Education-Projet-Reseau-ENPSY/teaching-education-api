package com.yowyob.teachingeducation.campus.adapter.out.persistence;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("campus_ressource_classe")
record RessourceClasseEntity(
        @Id UUID id,
        UUID institutionId,
        UUID classeId,
        String titre,
        String type,
        String etat,
        int version,
        LocalDate echeance,
        String fichierId,
        Instant creeLe) {
}
