package com.yowyob.teachingeducation.shared.securite;

import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import com.yowyob.teachingeducation.shared.isolation.InstitutionCouranteFilter;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Qui fait la requête, et dans quelle institution : à utiliser au début de CHAQUE cas
 * d'utilisation.
 *
 * <pre>
 *   // tout membre de l'institution
 *   contexte.institution().flatMap(ctx -&gt; repository.lister(ctx.institutionId(), page));
 *
 *   // formateurs et administrateurs seulement (403 sinon)
 *   contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR).flatMap(ctx -&gt; ...);
 *
 *   // hors institution (compte public, catalogue…)
 *   contexte.utilisateur().flatMap(moi -&gt; ...);
 *
 *   // administrateur de la plateforme
 *   contexte.administrateurPlateforme().flatMap(admin -&gt; ...);
 * </pre>
 *
 * Erreurs renvoyées : 401 sans utilisateur connecté ; 400 si l'en-tête X-Institution-Id manque ou
 * est mal formé ; 403 si l'utilisateur n'est pas membre de l'institution ou n'a pas le rôle.
 */
@Component
public class ContexteRequete {

    private final GererAutorisationsUseCase autorisations;

    public ContexteRequete(GererAutorisationsUseCase autorisations) {
        this.autorisations = autorisations;
    }

    /** Utilisateur connecté, ou erreur 401. */
    public Mono<UtilisateurCourant> utilisateur() {
        return ReactiveSecurityContextHolder.getContext()
                .map(SecurityContext::getAuthentication)
                .filter(Authentication::isAuthenticated)
                .filter(JwtAuthenticationToken.class::isInstance)
                .map(auth -> UtilisateurCourant.depuis(((JwtAuthenticationToken) auth).getToken()))
                .switchIfEmpty(Mono.error(Erreurs.NonAuthentifie::new));
    }

    /** Institution demandée, vérifiée : l'utilisateur en est membre (n'importe quel rôle). */
    public Mono<ContexteInstitution> institution() {
        return institution(new RoleCampus[0]);
    }

    /**
     * Institution demandée, vérifiée, et utilisateur titulaire d'au moins un des rôles donnés.
     * Sans rôle donné, tout membre est admis.
     */
    public Mono<ContexteInstitution> institution(RoleCampus... rolesAdmis) {
        return Mono.zip(utilisateur(), institutionDemandee())
                .flatMap(t -> autorisations.rolesDans(t.getT1().id(), t.getT2())
                        .map(roles -> new ContexteInstitution(t.getT2(), t.getT1(), roles)))
                .flatMap(ctx -> {
                    if (ctx.roles().isEmpty()) {
                        return Mono.error(new Erreurs.AccesRefuse("Vous n'êtes pas membre de cette institution."));
                    }
                    if (rolesAdmis.length > 0 && !ctx.aUnDe(rolesAdmis)) {
                        return Mono.error(new Erreurs.AccesRefuse());
                    }
                    return Mono.just(ctx);
                });
    }

    /** Utilisateur connecté ET administrateur de la plateforme, sinon 403. */
    public Mono<UtilisateurCourant> administrateurPlateforme() {
        return utilisateur().flatMap(moi -> autorisations.rolesPlateformeDe(moi.id())
                .flatMap(roles -> roles.contains(RolePlateforme.ADMINISTRATEUR)
                        ? Mono.just(moi)
                        : Mono.error(new Erreurs.AccesRefuse())));
    }

    /** Appel au Kernel au nom de l'utilisateur connecté (son jeton et son organisation Kernel). */
    public Mono<KernelAppel> appelKernel() {
        return utilisateur().map(moi -> KernelAppel.utilisateur(moi.jeton(), moi.organisationKernel()));
    }

    private static Mono<UUID> institutionDemandee() {
        return Mono.deferContextual(contexte -> {
            if (!contexte.hasKey(InstitutionCouranteFilter.CLE_CONTEXTE)) {
                return Mono.error(new Erreurs.RequeteInvalide("INSTITUTION_MANQUANTE",
                        "Précisez l'institution dans l'en-tête " + InstitutionCouranteFilter.EN_TETE + "."));
            }
            String valeur = contexte.get(InstitutionCouranteFilter.CLE_CONTEXTE);
            try {
                return Mono.just(UUID.fromString(valeur));
            } catch (IllegalArgumentException e) {
                return Mono.error(new Erreurs.RequeteInvalide("INSTITUTION_INVALIDE",
                        "L'en-tête " + InstitutionCouranteFilter.EN_TETE + " doit être un identifiant UUID."));
            }
        });
    }
}
