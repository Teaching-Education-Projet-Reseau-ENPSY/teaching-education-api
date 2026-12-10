package com.yowyob.teachingeducation.institutions.adapter.out.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/**
 * Entrée de l'historique immuable des décisions et transitions d'état d'une institution.
 */
@Table("institutions_historique_decision")
record HistoriqueDecisionEntity(
        @Id UUID id,
        UUID institutionId,
        String etatPrecedent,
        String nouvelEtat,
        String action,
        String motif,
        String auteurId,
        Instant creeLe) {
}
