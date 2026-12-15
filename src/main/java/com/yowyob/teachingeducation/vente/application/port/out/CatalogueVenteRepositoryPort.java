package com.yowyob.teachingeducation.vente.application.port.out;

import com.yowyob.teachingeducation.vente.domain.CoursVendable;
import com.yowyob.teachingeducation.vente.domain.OffreVendeur;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Cours vendables (projection du catalogue) et offres versionnées des vendeurs. */
public interface CatalogueVenteRepositoryPort {

    Mono<CoursVendable> cours(UUID coursId);

    /** Crée ou met à jour la projection, sauf si une version plus récente est déjà connue. */
    Mono<Void> enregistrerCours(CoursVendable cours);

    /** Marque le cours retiré, sauf si une version plus récente a été publiée depuis. */
    Mono<Void> retirerCours(UUID coursId, int version);

    /** Dernière version de l'offre, ou vide. */
    Mono<OffreVendeur> offre(UUID coursId);

    /** Ajoute une version ; {@code false} si cette version existe déjà (modification concurrente). */
    Mono<Boolean> ajouterOffre(OffreVendeur offre);
}
