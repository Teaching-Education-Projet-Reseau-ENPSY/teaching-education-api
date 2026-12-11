package com.yowyob.teachingeducation.evaluation.application.port.out;

import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Port de vérification des droits liés à la classe/matière dans le module campus (M4).
 */
public interface InscriptionsCampusPort {

    Mono<Boolean> enseigne(UUID institutionId, String formateurId, UUID matiereId);

    Mono<Boolean> estInscrit(UUID institutionId, String etudiantId, UUID matiereId);

    /** Étudiants inscrits à la matière, pour les notifier (nouveau devoir). */
    Flux<String> etudiantsInscrits(UUID institutionId, UUID matiereId);
}
