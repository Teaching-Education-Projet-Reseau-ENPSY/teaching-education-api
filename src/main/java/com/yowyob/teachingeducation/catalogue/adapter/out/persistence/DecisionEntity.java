package com.yowyob.teachingeducation.catalogue.adapter.out.persistence;

import com.yowyob.teachingeducation.shared.isolation.PorteeGlobale;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** Ligne de {@code catalogue_decision} : historique de revue, jamais modifié. */
@Table("catalogue_decision")
@PorteeGlobale(raison = "Rattachée à un cours ; le service contrôle le cours avant de lire son historique.")
record DecisionEntity(@Id UUID id, UUID coursId, int numero, String decision, String motif, String acteurId,
        Instant decideLe) {
}
