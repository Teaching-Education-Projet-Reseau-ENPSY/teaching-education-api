package com.yowyob.teachingeducation.catalogue.application.port.in;

import com.yowyob.teachingeducation.catalogue.domain.Attribution;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Co-formateurs d'un cours (CU38 ; TE-08-16, TE-08-52, TE-15-11). L'auteur, ou un administrateur du
 * campus pour un cours de campus, attribue et retire ; le module acces (M8) crée et révoque le droit
 * {@code CO_FORMATEUR} à partir des événements {@code catalogue.co_formateur.*}.
 */
public interface AttribuerCoursUseCase {

    /** Cours de campus : le co-formateur doit être formateur ou administrateur de l'institution. */
    Mono<Attribution> attribuer(UUID coursId, String coFormateurId);

    Flux<Attribution> coFormateurs(UUID coursId);

    Mono<Attribution> retirer(UUID coursId, String coFormateurId, String motif);

    /** Attributions actives de l'utilisateur connecté. */
    Flux<Attribution> mesAttributions();

    /** Ce que l'utilisateur connecté peut faire sur le cours (TE-08-52) ; 404 s'il ne peut rien. */
    Mono<Permissions> permissions(UUID coursId);

    enum Role { AUTEUR, ADMINISTRATEUR, CO_FORMATEUR }

    enum Action { CONSULTER, EDITER, NOUVELLE_VERSION, CHANGER_DIFFUSION, SOUMETTRE, GERER_CO_FORMATEURS }

    record Permissions(UUID coursId, Role role, List<Action> actions) {
    }
}
