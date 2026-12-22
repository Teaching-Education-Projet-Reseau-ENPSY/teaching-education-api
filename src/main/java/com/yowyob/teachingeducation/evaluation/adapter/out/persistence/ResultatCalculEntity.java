package com.yowyob.teachingeducation.evaluation.adapter.out.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("evaluation_resultat_calcul")
record ResultatCalculEntity(
        @Id UUID id,
        UUID institutionId,
        String etudiantId,
        UUID programmeVersionId,
        UUID semestreId,
        UUID reglementId,
        int reglementVersion,
        BigDecimal seuilValidation,
        BigDecimal moyenneSemestre,
        boolean nonEvalue,
        int creditsAcquis,
        int creditsTotaux,
        String snapshotJson,
        Instant calculeLe) {
}
