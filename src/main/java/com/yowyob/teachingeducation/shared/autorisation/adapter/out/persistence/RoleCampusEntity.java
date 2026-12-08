package com.yowyob.teachingeducation.shared.autorisation.adapter.out.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("autorisation_role_campus")
record RoleCampusEntity(@Id UUID id, UUID institutionId, String utilisateurId, String role, Instant attribueLe) {
}
