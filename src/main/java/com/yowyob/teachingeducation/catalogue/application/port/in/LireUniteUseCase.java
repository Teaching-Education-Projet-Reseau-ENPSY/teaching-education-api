package com.yowyob.teachingeducation.catalogue.application.port.in;

import com.yowyob.teachingeducation.catalogue.domain.TypeUnite;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Lire le contenu d'une unité (TE-08-10, RF-APP-01) : le droit est décidé par M8 (achat, inscription,
 * classe, co-formateur, ou son propre cours) ; le catalogue sert le contenu de la plus récente version
 * publiée une fois qui contient l'unité, avec un lien de lecture signé pour un fichier.
 */
public interface LireUniteUseCase {

    /** 404 si l'unité n'a jamais été publiée ; 403 avec le motif de M8 si la lecture est refusée. */
    Mono<UniteLue> lire(UUID uniteId);

    record UniteLue(UUID uniteId, UUID coursId, int version, UUID institutionId, String titre, TypeUnite type,
            boolean telechargeable, Integer nombreElements, String texte, String url, UUID fichierId,
            String lienLecture) {

        public UniteLue avecLien(String lien) {
            return new UniteLue(uniteId, coursId, version, institutionId, titre, type, telechargeable, nombreElements,
                    texte, url, fichierId, lien);
        }
    }
}
