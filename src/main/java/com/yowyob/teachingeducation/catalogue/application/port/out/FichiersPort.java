package com.yowyob.teachingeducation.catalogue.application.port.out;

import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Fichiers des unités de cours, par la façade fichiers du module plateforme (M9), seul point
 * d'appel au core FILE. {@code fichierId} est toujours l'identifiant (UUID) du fichier RATTACHÉ chez
 * M9, jamais l'identifiant Kernel.
 */
public interface FichiersPort {

    /**
     * Le fichier peut-il être déposé dans une unité par {@code deposantId} ? Il doit exister dans le
     * bon périmètre (fichier public pour un cours public, fichier de l'institution pour un cours de
     * campus), appartenir à {@code deposantId} et être un fichier de contenu. Sinon erreur
     * {@link FichierRefuse} : on ne publie jamais en aperçu le fichier de quelqu'un d'autre.
     *
     * @param institutionId {@code null} pour un cours public
     */
    Mono<Void> verifierDepot(UUID fichierId, String deposantId, UUID institutionId);

    /**
     * Lien de lecture signé et de courte durée (15 minutes au plus) d'un fichier PUBLIC ; vide si le
     * fichier n'est pas (ou plus) un fichier public.
     */
    Mono<String> lienPublic(UUID fichierId);

    /**
     * Lien de lecture signé (15 minutes au plus) du contenu d'une unité, pour qui a déjà le droit de
     * voir le cours (auteur, administrateur du campus, modérateur) : fichier public pour un cours
     * public, fichier de l'institution pour un cours de campus. Vide si le fichier n'est plus là.
     *
     * @param institutionId {@code null} pour un cours public
     */
    Mono<String> lien(UUID fichierId, UUID institutionId);

    /**
     * Le fichier peut-il servir de justificatif à {@code deposantId} ? Fichier hors campus, à lui,
     * d'usage JUSTIFICATIF ; sinon {@link FichierRefuse}.
     */
    Mono<Void> verifierJustificatif(UUID fichierId, String deposantId);

    /** Fichier absent, d'un autre propriétaire ou d'un autre périmètre ; traduit en 422 par le service. */
    final class FichierRefuse extends RuntimeException {

        public FichierRefuse(String message) {
            super(message);
        }
    }
}
