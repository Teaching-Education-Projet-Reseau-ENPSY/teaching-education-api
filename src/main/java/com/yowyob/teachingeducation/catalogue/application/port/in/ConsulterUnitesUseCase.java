package com.yowyob.teachingeducation.catalogue.application.port.in;

import com.yowyob.teachingeducation.catalogue.domain.TypeUnite;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Pour les autres modules (M8 : droits d'accès et progression) : ce que le catalogue sait d'une
 * unité, par son identifiant STABLE. De quoi remplacer {@code CatalogueUnitesProvisoire} de M8.
 * Seules comptent les versions déjà publiées une fois (publiée, remplacée ou retirée) : un brouillon
 * n'est lisible par personne d'autre que son auteur.
 */
public interface ConsulterUnitesUseCase {

    /** L'unité dans la plus récente version publiée une fois qui la contient ; vide si aucune. */
    Mono<UniteCatalogue> trouverUnite(UUID uniteId);

    /**
     * @param institutionId nul pour un cours public
     * @param numero        version du cours dont l'unité est tirée
     */
    record UniteCatalogue(UUID uniteId, UUID coursId, int numero, UUID institutionId, String auteurId,
            TypeUnite type, boolean obligatoire, boolean apercu, Integer nombreElements) {
    }
}
