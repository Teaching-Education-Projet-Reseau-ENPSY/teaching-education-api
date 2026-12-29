package com.yowyob.teachingeducation.catalogue.application.port.out;

import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterEtatCoursUseCase.EtatCours;
import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterUnitesUseCase.UniteCatalogue;
import com.yowyob.teachingeducation.catalogue.application.port.in.LireUniteUseCase;
import com.yowyob.teachingeducation.catalogue.domain.BadgesCours;
import com.yowyob.teachingeducation.catalogue.domain.CategorieUtilisee;
import com.yowyob.teachingeducation.catalogue.domain.Cours;
import com.yowyob.teachingeducation.catalogue.domain.Decision;
import com.yowyob.teachingeducation.catalogue.domain.FiltreEdition;
import com.yowyob.teachingeducation.catalogue.domain.RechercheCatalogue;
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
 *
 * <p>Verrou optimiste : {@link #modifierCours}, {@link #enregistrerVersion} et {@link #enregistrerEtat}
 * échouent ({@code OptimisticLockingFailureException}) si la ligne a changé depuis sa lecture, et
 * renvoient l'objet avec sa nouvelle révision.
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

    /**
     * Cours publics (gratuits ou payants) dont une version est publiée et qui répondent aux critères :
     * les plus pertinents d'abord s'il y a des mots-clés, sinon du plus récent au plus ancien.
     */
    Flux<ResumeCours> publicsPublies(RechercheCatalogue criteres, PageDemandee page);

    Mono<Long> compterPublicsPublies(RechercheCatalogue criteres);

    /** Cours PUBLICS d'un auteur, avec leur dernière version, du plus récent au plus ancien. */
    Flux<ResumeCours> publicsDeAuteur(String auteurId, FiltreEdition filtre, PageDemandee page);

    Mono<Long> compterPublicsDeAuteur(String auteurId, FiltreEdition filtre);

    /**
     * Cours privés d'UNE institution, avec leur dernière version, du plus récent au plus ancien.
     *
     * @param auteurId {@code null} pour tous les cours de l'institution, sinon ceux de cet auteur
     */
    Flux<ResumeCours> deInstitution(UUID institutionId, String auteurId, FiltreEdition filtre, PageDemandee page);

    Mono<Long> compterDeInstitution(UUID institutionId, String auteurId, FiltreEdition filtre);

    /** Catégories des formations publiques publiées, de la plus fournie à la moins fournie. */
    Flux<CategorieUtilisee> categoriesPubliques();

    /** Ajoute une ligne à l'historique de revue (jamais modifiée ensuite). */
    Mono<Decision> enregistrerDecision(Decision decision);

    /** Historique de revue d'un cours, du plus récent au plus ancien. */
    Flux<Decision> decisions(UUID coursId, PageDemandee page);

    Mono<Long> compterDecisions(UUID coursId);

    /** Badges d'une version : reconnaissance du cours, règle d'un émetteur vérifié sur cette version. */
    Mono<BadgesCours> badges(UUID coursId, int numero);

    /** Voir {@code ConsulterUnitesUseCase} : l'unité dans la plus récente version publiée une fois. */
    Mono<UniteCatalogue> unite(UUID uniteId);

    /** Unités de la plus récente version publiée une fois du cours, dans l'ordre du plan. */
    Flux<UniteCatalogue> unitesDuCours(UUID coursId);

    /** Voir {@code ConsulterEtatCoursUseCase} : vide si aucune version n'a jamais été publiée. */
    Mono<EtatCours> etatDuCours(UUID coursId);

    /** Contenu de l'unité dans la plus récente version publiée une fois (sans lien de lecture). */
    Mono<LireUniteUseCase.UniteLue> uniteALire(UUID uniteId);

    /** Cours publics dont la dernière version attend la modération, de la plus ancienne soumission à la plus récente. */
    Flux<ResumeCours> publicsEnRevue(PageDemandee page);

    Mono<Long> compterPublicsEnRevue();

    /** Cours privés d'UNE institution dont la dernière version attend sa validation. */
    Flux<ResumeCours> enRevueDeInstitution(UUID institutionId, PageDemandee page);

    Mono<Long> compterEnRevueDeInstitution(UUID institutionId);
}
