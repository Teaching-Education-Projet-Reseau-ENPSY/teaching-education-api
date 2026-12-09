package com.yowyob.teachingeducation.evaluation.adapter.out.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("evaluation_bulletin")
record BulletinEntity(
        @Id UUID id,
        UUID institutionId,
        String etudiantId,
        UUID programmeVersionId,
        UUID semestreId,
        int version,
        String statut,
        UUID remplaceParId,
        UUID calculId,
        String fichierId,
        String empreinteSha256,
        byte[] contenuPdf,
        String generePar,
        Instant genereLe) {
}
