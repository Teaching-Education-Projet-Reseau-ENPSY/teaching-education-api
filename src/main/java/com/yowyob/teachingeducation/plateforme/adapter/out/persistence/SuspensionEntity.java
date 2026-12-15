package com.yowyob.teachingeducation.plateforme.adapter.out.persistence;

import com.yowyob.teachingeducation.shared.isolation.PorteeGlobale;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("plateforme_suspension")
@PorteeGlobale(raison = "Suspension d'un utilisateur au niveau de la plateforme, hors institution.")
record SuspensionEntity(
        @Id UUID id,
        String utilisateurId,
        String motif,
        String auteurId,
        Instant debut,
        Instant fin) {
}
