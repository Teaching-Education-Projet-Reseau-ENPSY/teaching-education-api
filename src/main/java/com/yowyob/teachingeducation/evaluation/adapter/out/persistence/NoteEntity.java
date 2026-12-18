package com.yowyob.teachingeducation.evaluation.adapter.out.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("evaluation_note")
record NoteEntity(
        @Id UUID id,
        UUID institutionId,
        UUID evaluationId,
        String etudiantId,
        BigDecimal valeurBrute,
        String statutPresence,
        String statut,
        int versionCourante,
        String motifDerniereCorrection,
        String auteurId,
        Instant creeLe,
        Instant publieLe,
        Instant modifieLe) {
}
