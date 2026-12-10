package com.yowyob.teachingeducation.acces.adapter.in.web;

import com.yowyob.teachingeducation.acces.domain.ContexteUtilisateur;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Extrait l'utilisateur et son institution du jeton du Kernel.
 * À ALIGNER avec M1 : le nom de la revendication de l'institution ("organization_id" ici)
 * est une hypothèse tant que le socle de sécurité n'est pas figé.
 */
final class ContexteUtilisateurJwt {

    static final String REVENDICATION_INSTITUTION = "organization_id";

    private ContexteUtilisateurJwt() {
    }

    static ContexteUtilisateur depuis(Jwt jwt) {
        String institution = jwt.getClaimAsString(REVENDICATION_INSTITUTION);
        return new ContexteUtilisateur(jwt.getSubject(), institution == null || institution.isBlank() ? null : institution);
    }
}
