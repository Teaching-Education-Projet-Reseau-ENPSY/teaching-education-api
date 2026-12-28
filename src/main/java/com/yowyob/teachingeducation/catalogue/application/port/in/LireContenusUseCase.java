package com.yowyob.teachingeducation.catalogue.application.port.in;

import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CoursDetail;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Liens de lecture des contenus d'un cours, pour que l'auteur, l'administrateur du campus ou le
 * modérateur puissent ouvrir les fichiers qu'ils examinent. Ne s'applique qu'à un
 * {@link CoursDetail} obtenu par {@link GererCoursUseCase#consulter} ou
 * {@link ModererCoursUseCase#examiner}, qui ont déjà contrôlé le droit de voir le cours.
 */
public interface LireContenusUseCase {

    /** Lien signé (15 minutes au plus) par unité à contenu fichier ; une unité sans fichier n'y figure pas. */
    Mono<Map<UUID, String>> liensDeLecture(CoursDetail detail);
}
