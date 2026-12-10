package com.yowyob.teachingeducation.shared.web;

import org.springframework.http.HttpStatus;

/**
 * Erreurs attendues, par statut HTTP. Exemple :
 * <pre>
 *   return repository.trouver(id, institutionId)
 *       .switchIfEmpty(Mono.error(new Erreurs.RessourceIntrouvable("Mémo introuvable.")));
 * </pre>
 */
public final class Erreurs {

    private Erreurs() {
    }

    /** 400 : requête incomplète ou incohérente. */
    public static class RequeteInvalide extends ErreurApplication {
        public RequeteInvalide(String code, String message) {
            super(HttpStatus.BAD_REQUEST, code, message);
        }
    }

    /** 401 : aucun utilisateur connecté. */
    public static class NonAuthentifie extends ErreurApplication {
        public NonAuthentifie() {
            super(HttpStatus.UNAUTHORIZED, "NON_AUTHENTIFIE", "Vous devez être connecté.");
        }
    }

    /**
     * 403 : utilisateur connecté mais sans le droit demandé. Message volontairement neutre : il ne
     * dit pas si la ressource existe.
     */
    public static class AccesRefuse extends ErreurApplication {
        public AccesRefuse() {
            this("Vous n'avez pas accès à cette ressource.");
        }

        public AccesRefuse(String message) {
            this("ACCES_REFUSE", message);
        }

        public AccesRefuse(String code, String message) {
            super(HttpStatus.FORBIDDEN, code, message);
        }
    }

    /** 403 : compte suspendu (CU51). */
    public static class CompteSuspendu extends AccesRefuse {
        public CompteSuspendu() {
            super("COMPTE_SUSPENDU", "Votre compte est suspendu.");
        }
    }

    /**
     * 404 : ressource absente, OU présente dans une autre institution. Les deux cas doivent être
     * indiscernables (RNF-06).
     */
    public static class RessourceIntrouvable extends ErreurApplication {
        public RessourceIntrouvable(String message) {
            super(HttpStatus.NOT_FOUND, "RESSOURCE_INTROUVABLE", message);
        }
    }

    /** 409 : conflit avec l'état actuel (doublon, version dépassée). */
    public static class Conflit extends ErreurApplication {
        public Conflit(String code, String message) {
            super(HttpStatus.CONFLICT, code, message);
        }
    }

    /** 422 : règle métier violée (ex. retrait du dernier administrateur). */
    public static class RegleMetier extends ErreurApplication {
        public RegleMetier(String code, String message) {
            super(HttpStatus.UNPROCESSABLE_CONTENT, code, message);
        }
    }
}
