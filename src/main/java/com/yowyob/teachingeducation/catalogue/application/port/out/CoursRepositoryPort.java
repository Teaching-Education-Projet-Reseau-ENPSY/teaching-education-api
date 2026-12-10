package com.yowyob.teachingeducation.catalogue.application.port.out;

import com.yowyob.teachingeducation.catalogue.domain.Cours;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Persistance des cours et de leurs versions.
 *
 * <p>ÉCART ASSUMÉ à la règle « toute méthode filtre sur l'institution » (CONVENTIONS §5) : un
 * cours est soit privé campus (institution), soit public (aucune institution). {@link #trouverCours}
 * ne filtre donc pas ; le SERVICE contrôle immédiatement le périmètre du cours obtenu (institution
 * du contexte pour un cours de campus, auteur ou publication pour un cours public) et ne le
 * renvoie jamais sans ce contrôle. Les versions, sections et unités ne sont atteintes qu'à partir
 * d'un cours déjà contrôlé.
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

    Mono<VersionCours> derniereVersion(UUID coursId);

    Mono<VersionCours> version(UUID coursId, int numero);

    /** La version actuellement publiée, s'il y en a une. */
    Mono<VersionCours> versionPubliee(UUID coursId);
}
