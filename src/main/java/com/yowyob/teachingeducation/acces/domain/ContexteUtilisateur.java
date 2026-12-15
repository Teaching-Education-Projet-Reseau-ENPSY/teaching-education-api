package com.yowyob.teachingeducation.acces.domain;

import java.util.Objects;
import java.util.UUID;

/** Utilisateur authentifié et, s'il agit dans un campus, l'institution vérifiée par le socle. */
public record ContexteUtilisateur(String utilisateurId, UUID institutionId) {
    public ContexteUtilisateur {
        Objects.requireNonNull(utilisateurId, "utilisateurId");
    }
}
