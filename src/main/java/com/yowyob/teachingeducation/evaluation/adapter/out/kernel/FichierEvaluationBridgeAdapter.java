package com.yowyob.teachingeducation.evaluation.adapter.out.kernel;

import com.yowyob.teachingeducation.evaluation.application.port.out.FichierEvaluationPort;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Pont vers la façade FILE du module plateforme (M9). Conformément à docs/CONVENTIONS.md, le
 * module évaluation n'appelle pas FileKernelClient directement : lorsque M9 exposera son port
 * d'entrée d'archivage, cet adaptateur lui déléguera l'envoi.
 */
@Component
class FichierEvaluationBridgeAdapter implements FichierEvaluationPort {

    private static final Logger LOGGER = LoggerFactory.getLogger(FichierEvaluationBridgeAdapter.class);

    @Override
    public Mono<String> enregistrerBulletinPdf(UUID institutionId, UUID bulletinId, String nomFichier, byte[] contenu) {
        LOGGER.debug("Archivage bulletin PDF prêt pour la façade M9 : institution={}, fichier={}, taille={}",
                institutionId, nomFichier, contenu.length);
        return Mono.just("eval-bulletin://" + institutionId + "/" + bulletinId);
    }
}
