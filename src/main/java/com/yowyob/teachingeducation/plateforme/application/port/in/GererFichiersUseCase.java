package com.yowyob.teachingeducation.plateforme.application.port.in;

import com.yowyob.teachingeducation.plateforme.domain.Fichier;
import com.yowyob.teachingeducation.plateforme.domain.LienSigne;
import com.yowyob.teachingeducation.plateforme.domain.UsageFichier;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.time.Duration;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Façade fichiers : seul point d'entrée FILE pour tous les modules.
 *
 * <p>Le navigateur téléverse via le BFF Kernel, puis l'API enregistre l'identifiant ({@link #rattacher}).
 * Un lien signé n'est délivré qu'après contrôle d'appartenance (campus) ou d'appel inter-module (M8).
 */
public interface GererFichiersUseCase {

    Mono<Fichier> rattacher(RattacherFichierCommande commande);

    /** Fichier catalogue / public, sans institution. */
    Mono<Fichier> rattacherPublic(RattacherFichierCommande commande);

    /** Vérifie le propriétaire et l'usage justificatif avant le rattachement au dossier M3. */
    Mono<Fichier> verifierEtRattacherPieceInstitution(String kernelFileId, UUID institutionId);

    Mono<PageReponse<Fichier>> lister(PageDemandee page);

    Mono<PageReponse<Fichier>> listerPublics(PageDemandee page);

    Mono<Fichier> consulter(UUID fichierId);

    Mono<LienSigne> ouvrir(UUID fichierId, Duration duree);

    /**
     * Appel inter-module (M8) : le module appelant a déjà vérifié le droit de lecture.
     * 404 si le fichier n'appartient pas à {@code institutionId}.
     */
    Mono<LienSigne> ouvrirApresControle(UUID fichierId, UUID institutionId, Duration duree);

    Mono<LienSigne> ouvrirPublicApresControle(UUID fichierId, Duration duree);

    /**
     * Appel inter-module (M6, dépôt d'un contenu de cours) : le fichier rattaché, pour que le module
     * appelant vérifie son propriétaire et son usage. Aucun lien n'est délivré.
     *
     * @param institutionId {@code null} pour un fichier public ; sinon le fichier doit appartenir à
     *                      cette institution
     * @return 404 si le fichier n'existe pas dans ce périmètre
     */
    Mono<Fichier> trouverApresControle(UUID fichierId, UUID institutionId);

    record RattacherFichierCommande(String kernelFileId, UsageFichier usage, String nom, String typeMime,
            long tailleOctets) {
    }
}
