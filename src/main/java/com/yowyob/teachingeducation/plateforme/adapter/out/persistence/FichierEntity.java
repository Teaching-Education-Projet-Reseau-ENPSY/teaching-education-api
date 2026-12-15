package com.yowyob.teachingeducation.plateforme.adapter.out.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("plateforme_fichier")
record FichierEntity(
        @Id UUID id,
        String kernelFileId,
        UUID institutionId,
        String proprietaireId,
        String usage,
        String nom,
        String typeMime,
        long tailleOctets,
        Instant creeLe) {
}
