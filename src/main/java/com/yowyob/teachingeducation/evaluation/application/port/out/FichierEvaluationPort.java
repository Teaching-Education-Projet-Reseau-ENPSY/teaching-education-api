package com.yowyob.teachingeducation.evaluation.application.port.out;

import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Port d'archivage des bulletins PDF (à relier à la façade FILE du module plateforme M9).
 */
public interface FichierEvaluationPort {

    Mono<String> enregistrerBulletinPdf(UUID institutionId, UUID bulletinId, String nomFichier, byte[] contenu);
}
