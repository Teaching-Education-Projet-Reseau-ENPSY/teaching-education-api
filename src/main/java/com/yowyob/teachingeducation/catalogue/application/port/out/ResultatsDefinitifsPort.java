package com.yowyob.teachingeducation.catalogue.application.port.out;

import com.yowyob.teachingeducation.catalogue.domain.ResultatPublie;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Résultat définitif d'un semestre lu chez M5 (contrat M5/M6), quand aucun événement
 * {@code evaluation.resultats.publies} n'a été reçu (résultats publiés avant le déploiement de M6).
 */
@FunctionalInterface
public interface ResultatsDefinitifsPort {

    /** Vide si M5 n'a pas de résultat définitif pour ce semestre. */
    Mono<ResultatPublie> definitif(UUID institutionId, String etudiantId, String programmeVersionId,
            String semestreId);
}
