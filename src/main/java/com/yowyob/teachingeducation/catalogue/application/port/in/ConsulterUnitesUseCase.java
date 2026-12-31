package com.yowyob.teachingeducation.catalogue.application.port.in;

import com.yowyob.teachingeducation.catalogue.domain.TypeUnite;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Pour les autres modules (M8 : droits d'accès et progression) : ce que le catalogue sait d'une
 * unité, par son identifiant STABLE. Seules comptent les versions déjà publiées une fois (publiée,
 * remplacée ou retirée) : un brouillon n'est lisible par personne d'autre que son auteur.
 */
public interface ConsulterUnitesUseCase {

    /** L'unité dans la plus récente version publiée une fois qui la contient ; vide si aucune. */
    Mono<UniteCatalogue> trouverUnite(UUID uniteId);

    /**
     * Unités de la plus récente version publiée une fois du cours, dans l'ordre du plan. Un cours retiré
     * y répond aussi : pour savoir s'il est en ligne, voir {@link ConsulterEtatCoursUseCase}.
     */
    Flux<UniteCatalogue> unitesDuCours(UUID coursId);

    /**
     * @param institutionId  nul pour un cours public
     * @param numero         version du cours dont l'unité est tirée
     * @param nombreElements pages, minutes ou questions ; nul si l'auteur ne l'a pas donné
     */
    record UniteCatalogue(UUID uniteId, UUID coursId, int numero, UUID institutionId, String auteurId,
            TypeUnite type, boolean obligatoire, boolean apercu, Integer nombreElements, boolean telechargeable) {
    }
}
