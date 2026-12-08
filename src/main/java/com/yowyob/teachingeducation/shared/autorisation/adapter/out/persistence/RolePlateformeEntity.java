package com.yowyob.teachingeducation.shared.autorisation.adapter.out.persistence;

import com.yowyob.teachingeducation.shared.isolation.PorteeGlobale;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("autorisation_role_plateforme")
@PorteeGlobale(raison = "Les rôles de la plateforme ne dépendent d'aucune institution.")
record RolePlateformeEntity(@Id UUID id, String utilisateurId, String role, Instant attribueLe) {
}
