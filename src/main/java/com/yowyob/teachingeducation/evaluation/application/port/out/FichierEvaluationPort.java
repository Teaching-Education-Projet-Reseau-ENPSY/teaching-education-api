package com.yowyob.teachingeducation.evaluation.application.port.out;

import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Port d'archivage des bulletins PDF, relié à la façade FILE du module plateforme (M9). Le PDF est
 * conservé dans le core FILE ; la lecture passe par un lien signé de courte durée.
 */
public interface FichierEvaluationPort {

    /** Dépose le PDF dans le core FILE et renvoie l'identifiant du fichier (façade M9). */
    Mono<UUID> enregistrerBulletinPdf(UUID institutionId, String generePar, String nomFichier, byte[] contenu);

    /** Lien signé de lecture ; 404 si le fichier n'appartient pas à l'institution. */
    Mono<LienBulletin> ouvrirBulletin(UUID fichierId, UUID institutionId);

    record LienBulletin(String url, Instant expireLe) {
    }
}
