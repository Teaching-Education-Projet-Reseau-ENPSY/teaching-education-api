package com.yowyob.teachingeducation.catalogue.application.port.out;

import com.yowyob.teachingeducation.catalogue.domain.Cours;
import com.yowyob.teachingeducation.catalogue.domain.ResumeCours;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Persistance des cours et de leurs versions.
 *
 * <p>ÉCART ASSUMÉ à la règle « toute méthode filtre sur l'institution » (CONVENTIONS §5) : un
 * cours est soit privé campus (institution), soit public (aucune institution). {@link #trouverCours}
 * ne filtre donc pas ; le SERVICE contrôle immédiatement le périmètre du cours obtenu (institution
 * du contexte pour un cours de campus, auteur ou publication pour un cours public) et ne le
 * renvoie jamais sans ce contrôle. Les versions, sections et unités ne sont atteintes qu'à partir
 * d'un cours déjà contrôlé. Les listes, elles, filtrent dans la requête : publiques sans
 * institution, ou limitées à UNE institution.
 */
public interface CoursRepositoryPort {

    Mono<Cours> enregistrerCours(Cours cours);

    /** Sans filtre d'institution : voir la note de l'interface. */
    Mono<Cours> trouverCours(UUID coursId);

    /** Met à jour le mode de diffusion. */
    Mono<Cours> modifierCours(Cours cours);

    /** Crée la version ET sa structure. */
    Mono<VersionCours> insererVersion(VersionCours version);

    /** Met à jour la version et REMPLACE sa structure (sections et unités) par celle donnée. */
    Mono<VersionCours> enregistrerVersion(VersionCours version);

    /**
     * Met à jour l'ÉTAT de la version (état, motif, date de publication) sans toucher à sa
     * structure : c'est le seul enregistrement permis pour une version en revue ou publiée.
     */
    Mono<VersionCours> enregistrerEtat(VersionCours version);

    Mono<VersionCours> derniereVersion(UUID coursId);

    Mono<VersionCours> version(UUID coursId, int numero);

    /** La version actuellement publiée, s'il y en a une. */
    Mono<VersionCours> versionPubliee(UUID coursId);

    /** Cours publics (gratuits ou payants) dont une version est publiée, du plus récent au plus ancien. */
    Flux<ResumeCours> publicsPublies(PageDemandee page);

    Mono<Long> compterPublicsPublies();

    /** Cours publics dont la dernière version attend la modération, du plus ancien au plus récent. */
    Flux<ResumeCours> publicsEnRevue(PageDemandee page);

    Mono<Long> compterPublicsEnRevue();

    /** Cours privés d'UNE institution dont la dernière version attend sa validation. */
    Flux<ResumeCours> enRevueDeInstitution(UUID institutionId, PageDemandee page);

    Mono<Long> compterEnRevueDeInstitution(UUID institutionId);
}
