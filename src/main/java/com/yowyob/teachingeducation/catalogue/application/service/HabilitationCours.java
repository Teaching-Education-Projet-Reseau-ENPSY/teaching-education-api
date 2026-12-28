package com.yowyob.teachingeducation.catalogue.application.service;

import com.yowyob.teachingeducation.catalogue.application.port.in.AttribuerCoursUseCase.Role;
import com.yowyob.teachingeducation.catalogue.application.port.out.AttributionsRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.CoursRepositoryPort;
import com.yowyob.teachingeducation.catalogue.domain.Cours;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.ErreurApplication;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Qui agit sur un cours, et à quel titre : son auteur ; pour un cours de campus, un administrateur de
 * l'institution ; un co-formateur dont l'attribution est active. Un cours qu'on n'a pas le droit de voir
 * répond 404 (son existence n'est pas révélée) ; un formateur du campus sans rôle sur le cours, 403.
 */
final class HabilitationCours {

    static final String COURS_INTROUVABLE = "Cours introuvable.";

    private final ContexteRequete contexte;
    private final CoursRepositoryPort depot;
    private final AttributionsRepositoryPort attributions;

    HabilitationCours(ContexteRequete contexte, CoursRepositoryPort depot, AttributionsRepositoryPort attributions) {
        this.contexte = contexte;
        this.depot = depot;
        this.attributions = attributions;
    }

    /** Le cours et le rôle de l'utilisateur connecté sur lui. */
    Mono<Acteur> acteur(UUID coursId) {
        return depot.trouverCours(coursId)
                .switchIfEmpty(Mono.error(HabilitationCours::introuvable))
                .flatMap(cours -> cours.estDuCampus() ? campus(cours) : horsCampus(cours));
    }

    /** Comme {@link #acteur}, en refusant le co-formateur (diffusion, soumission, co-formateurs) : 403. */
    Mono<Acteur> gestionnaire(UUID coursId) {
        return acteur(coursId).flatMap(a -> a.role() == Role.CO_FORMATEUR
                ? Mono.error(new Erreurs.AccesRefuse("CO_FORMATEUR_LIMITE",
                        "Un co-formateur édite le cours ; seul son auteur en décide la diffusion et la publication."))
                : Mono.just(a));
    }

    private Mono<Acteur> horsCampus(Cours cours) {
        return contexte.utilisateur().flatMap(moi -> cours.estDe(moi.id())
                ? Mono.just(new Acteur(cours, moi.id(), Role.AUTEUR))
                : coFormateur(cours, moi.id()).switchIfEmpty(Mono.error(introuvable())));
    }

    private Mono<Acteur> campus(Cours cours) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                // en-tête absent, non-membre ou rôle insuffisant : le cours reste introuvable
                .onErrorMap(ErreurApplication.class, e -> introuvable())
                .flatMap(ctx -> {
                    if (!ctx.institutionId().equals(cours.institutionId())) {
                        return Mono.error(introuvable());
                    }
                    if (cours.estDe(ctx.utilisateurId())) {
                        return Mono.just(new Acteur(cours, ctx.utilisateurId(), Role.AUTEUR));
                    }
                    if (ctx.a(RoleCampus.ADMINISTRATEUR)) {
                        return Mono.just(new Acteur(cours, ctx.utilisateurId(), Role.ADMINISTRATEUR));
                    }
                    return coFormateur(cours, ctx.utilisateurId()).switchIfEmpty(Mono.error(new Erreurs.AccesRefuse(
                            "Seul l'auteur, un co-formateur ou un administrateur peut modifier ce cours.")));
                });
    }

    private Mono<Acteur> coFormateur(Cours cours, String utilisateurId) {
        return attributions.active(cours.id(), utilisateurId).map(a -> new Acteur(cours, utilisateurId,
                Role.CO_FORMATEUR));
    }

    static Erreurs.RessourceIntrouvable introuvable() {
        return new Erreurs.RessourceIntrouvable(COURS_INTROUVABLE);
    }

    /** Cours contrôlé, utilisateur qui agit dessus et son rôle. */
    record Acteur(Cours cours, String acteurId, Role role) {
    }
}
