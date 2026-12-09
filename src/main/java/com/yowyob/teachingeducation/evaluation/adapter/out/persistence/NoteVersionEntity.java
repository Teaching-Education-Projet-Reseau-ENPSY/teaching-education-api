package com.yowyob.teachingeducation.evaluation.adapter.out.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("evaluation_note_version")
record NoteVersionEntity(
        @Id UUID id,
        UUID institutionId,
        UUID noteId,
        int version,
        UUID versionPrecedenteId,
        BigDecimal valeurBrute,
        String statutPresence,
        String motifCorrection,
        String auteurId,
        Instant creeLe) {
}
