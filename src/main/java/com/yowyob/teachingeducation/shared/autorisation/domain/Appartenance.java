package com.yowyob.teachingeducation.shared.autorisation.domain;

import java.util.Set;
import java.util.UUID;

/** Rôles d'un utilisateur dans une institution. */
public record Appartenance(UUID institutionId, String utilisateurId, Set<RoleCampus> roles) {
}
