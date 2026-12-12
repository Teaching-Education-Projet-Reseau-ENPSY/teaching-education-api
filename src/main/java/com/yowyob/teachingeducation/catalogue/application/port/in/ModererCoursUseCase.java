package com.yowyob.teachingeducation.catalogue.application.port.in;

import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CoursDetail;
import com.yowyob.teachingeducation.catalogue.domain.ResumeCours;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Décision sur une version soumise à la revue (RF-CTN-02, RF-CTN-03).
 *
 * <ul>
 *   <li>cours PUBLIC : décidé par un administrateur de la plateforme ;</li>
 *   <li>cours PRIVE_CAMPUS : décidé par un administrateur de SON institution (en-tête
 *       {@code X-Institution-Id}).</li>
 * </ul>
 *
 * Quelqu'un qui n'a pas le droit de décider sur un cours le voit « introuvable » (404). Chaque
 * décision est journalisée.
 */
public interface ModererCoursUseCase {

    /** File de modération de la plateforme : cours publics en revue (administrateur de la plateforme). */
    Mono<PageReponse<ResumeCours>> enRevue(PageDemandee page);

    /** File de validation de l'institution courante (administrateur d'institution). */
    Mono<PageReponse<ResumeCours>> enRevueDuCampus(PageDemandee page);

    /** La version en revue, avec ses contenus, pour l'examiner. 404 si aucune version n'est en revue. */
    Mono<CoursDetail> examiner(UUID coursId);

    /**
     * Publie la version en revue. La version publiée jusque-là passe à REMPLACEE, dans la même
     * transaction. Publie {@code catalogue.cours.publie}.
     */
    Mono<CoursDetail> publier(UUID coursId);

    /**
     * Comme {@link #publier(UUID)}, sur la révision examinée (TE-08-08) : si la version a changé depuis
     * (refusée puis corrigée et resoumise par exemple), 409 {@code REVISION_DEPASSEE} et rien n'est décidé.
     *
     * @param revision {@code null} pour ne pas contrôler
     */
    Mono<CoursDetail> publier(UUID coursId, Long revision);

    /** Refuse la version en revue, avec motif obligatoire ; l'auteur la corrige puis la soumet de nouveau. */
    Mono<CoursDetail> refuser(UUID coursId, String motif);

    /** Comme {@link #refuser(UUID, String)}, sur la révision examinée ; {@code null} pour ne pas contrôler. */
    Mono<CoursDetail> refuser(UUID coursId, String motif, Long revision);

    /**
     * Retire la version publiée, avec motif obligatoire : le cours quitte le catalogue, ses
     * détenteurs gardent la version payée. Publie {@code catalogue.cours.retire}.
     */
    Mono<CoursDetail> retirer(UUID coursId, String motif);
}
