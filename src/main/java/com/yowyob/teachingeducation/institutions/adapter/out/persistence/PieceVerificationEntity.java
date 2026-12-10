package com.yowyob.teachingeducation.institutions.adapter.out.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/**
 * Pièce justificative rattachée au dossier d'une institution.
 */
@Table("institutions_piece_verification")
record PieceVerificationEntity(
        @Id UUID id,
        UUID institutionId,
        String referenceFichier,
        Instant creeLe) {
}
