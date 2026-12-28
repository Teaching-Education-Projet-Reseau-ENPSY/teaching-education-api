package com.yowyob.teachingeducation.shared.securite;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Utilisateur authentifié par un jeton du Kernel.
 *
 * @param id                 identifiant de l'utilisateur dans le Kernel (claim {@code sub}) ; c'est
 *                           la clé utilisée par tous nos modules pour désigner un utilisateur
 * @param email              adresse e-mail, si le jeton la porte
 * @param emailVerifie       e-mail vérifié par Yowyob
 * @param nomUtilisateur     nom d'utilisateur Yowyob (claim {@code preferredUsername})
 * @param organisationKernel organisation Kernel active dans la session (claim {@code organizationId})
 * @param permissions        permissions Kernel (claim {@code permissions})
 * @param jeton              jeton brut, pour appeler le Kernel au nom de l'utilisateur
 */
public record UtilisateurCourant(
        String id,
        String email,
        boolean emailVerifie,
        String nomUtilisateur,
        String organisationKernel,
        Set<String> permissions,
        String jeton) {

    /** Compatibilité pour les appels qui ne portent pas de contrôle d'e-mail vérifié. */
    public UtilisateurCourant(
            String id,
            String email,
            String nomUtilisateur,
            String organisationKernel,
            Set<String> permissions,
            String jeton) {
        this(id, email, false, nomUtilisateur, organisationKernel, permissions, jeton);
    }

    public static UtilisateurCourant depuis(Jwt jwt) {
        return new UtilisateurCourant(
                jwt.getSubject(),
                jwt.getClaimAsString("email"),
                emailVerifie(jwt),
                jwt.getClaimAsString("preferredUsername"),
                jwt.getClaimAsString("organizationId"),
                Set.copyOf(liste(jwt.getClaim("permissions"))),
                jwt.getTokenValue());
    }

    private static boolean emailVerifie(Jwt jwt) {
        Boolean valeur = jwt.getClaimAsBoolean("emailVerified");
        if (valeur == null) {
            valeur = jwt.getClaimAsBoolean("email_verified");
        }
        return Boolean.TRUE.equals(valeur);
    }

    private static List<String> liste(Object valeur) {
        if (valeur instanceof Collection<?> c) {
            return c.stream().map(String::valueOf).toList();
        }
        if (valeur instanceof String s && !s.isBlank()) {
            return List.of(s.split("[ ,]+"));
        }
        return List.of();
    }

    /** Le jeton n'apparaît jamais dans les journaux. */
    @Override
    public String toString() {
        return "UtilisateurCourant[id=" + id + ", nomUtilisateur=" + nomUtilisateur + "]";
    }
}
