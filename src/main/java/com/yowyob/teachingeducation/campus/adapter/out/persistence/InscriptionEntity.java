package com.yowyob.teachingeducation.campus.adapter.out.persistence;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("campus_inscription")
record InscriptionEntity(
        @Id UUID id,
        UUID institutionId,
        String etudiantId,
        UUID programmeId,
        LocalDate dateInscription,
        String etat,
        Instant creeLe) {
}