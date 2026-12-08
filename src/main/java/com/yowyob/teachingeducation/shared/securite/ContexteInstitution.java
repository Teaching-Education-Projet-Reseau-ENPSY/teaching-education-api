package com.yowyob.teachingeducation.shared.securite;

import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;

/**
 * Institution dans laquelle l'utilisateur agit, VÉRIFIÉE : il en est membre, avec ces rôles.
 *
 * C'est la seule source admise de {@code institutionId} dans un cas d'utilisation : jamais un
 * identifiant lu directement dans la requête.
 */
public record ContexteInstitution(UUID institutionId, UtilisateurCourant utilisateur, Set<RoleCampus> roles) {

    public boolean a(RoleCampus role) {
        return roles.contains(role);
    }

    public boolean aUnDe(RoleCampus... candidats) {
        return Arrays.stream(candidats).anyMatch(roles::contains);
    }

    public String utilisateurId() {
        return utilisateur.id();
    }
}
