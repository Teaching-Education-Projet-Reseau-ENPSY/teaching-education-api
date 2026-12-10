package com.yowyob.teachingeducation.acces.domain;

import java.util.Objects;

/** Utilisateur authentifié : son identifiant et, pour un compte campus, son institution. */
public record ContexteUtilisateur(String utilisateurId, String institutionId) {
    public ContexteUtilisateur {
        Objects.requireNonNull(utilisateurId, "utilisateurId");
    }
}
