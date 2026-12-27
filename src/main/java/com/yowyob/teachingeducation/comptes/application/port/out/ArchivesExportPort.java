package com.yowyob.teachingeducation.comptes.application.port.out;

import com.yowyob.teachingeducation.comptes.application.port.in.ExporterDonneesUseCase.Lien;
import java.time.Duration;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Rangement des archives d'export. Provisoire : la façade fichiers de M9 ne range pas encore un
 * fichier produit par le serveur ; l'adaptateur adapter.archives garde l'archive en base et délivre
 * un lien signé. À rebrancher sur M9 (usage EXPORT_DONNEES, sans institution) sans changer le service.
 */
public interface ArchivesExportPort {

    Mono<Void> ranger(UUID exportId, String utilisateurId, byte[] contenu);

    /** Lien de téléchargement valable {@code duree}. */
    Mono<Lien> lien(UUID exportId, Duration duree);

    /** Sans effet si l'archive n'existe pas. */
    Mono<Void> supprimer(UUID exportId);
}
