package com.yowyob.teachingeducation.campus.adapter.out.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("campus_matiere")
record MatiereEntity(
        @Id UUID id,
        UUID institutionId,
        UUID ueId,
        String formateurId,
        String intitule,
        BigDecimal coefficient,
        Instant creeLe) {
}