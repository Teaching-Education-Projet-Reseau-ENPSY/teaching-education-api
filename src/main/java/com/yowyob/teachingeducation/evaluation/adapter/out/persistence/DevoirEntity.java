package com.yowyob.teachingeducation.evaluation.adapter.out.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("evaluation_devoir")
record DevoirEntity(
        @Id UUID id,
        UUID institutionId,
        UUID matiereId,
        String titre,
        String consignes,
        Instant dateLimite,
        Long tailleMaxOctets,
        String typesAutorises,
        String statut,
        int version,
        String createurId,
        Instant creeLe,
        Instant modifieLe,
        Instant publieLe,
        Instant fermeLe) {
}
