package com.yowyob.teachingeducation.plateforme.adapter.out.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("plateforme_acces_support")
record AccesSupportEntity(
        @Id UUID id,
        UUID institutionId,
        String motif,
        String demandeurId,
        String etat,
        Instant demandeLe,
        Instant decideLe,
        String decideurId,
        Instant expireLe,
        boolean notesAutorisees,
        boolean copiesAutorisees) {
}
