package com.yowyob.teachingeducation.evaluation.adapter.out.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("evaluation_devoir_version")
record DevoirVersionEntity(
        @Id UUID id,
        UUID institutionId,
        UUID devoirId,
        int version,
        String titre,
        String consignes,
        Instant dateLimite,
        String modifiePar,
        Instant modifieLe) {
}
