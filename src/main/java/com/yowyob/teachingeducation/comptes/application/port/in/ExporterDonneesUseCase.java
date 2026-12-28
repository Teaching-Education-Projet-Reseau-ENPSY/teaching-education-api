package com.yowyob.teachingeducation.comptes.application.port.in;

import com.yowyob.teachingeducation.comptes.domain.ExportDonnees;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.net.URI;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * CU02, étapes 3-4 : export des données de l'utilisateur connecté (contrat comptes.yaml). Comme
 * les autres cas de CU02, réservé aux comptes publics (403 COMPTE_CAMPUS sinon) ; un export
 * appartenant à un autre utilisateur donne 404.
 */
public interface ExporterDonneesUseCase {

    /**
     * Enregistre la demande (EN_PREPARATION) et lance la production de l'archive en tâche de fond.
     * 409 EXPORT_EN_COURS si une demande est déjà en préparation.
     */
    Mono<ExportDonnees> demander();

    /** Mes demandes, plus récentes d'abord. */
    Mono<PageReponse<ExportDonnees>> lister(PageDemandee page);

    Mono<ExportDonnees> consulter(UUID exportId);

    /**
     * Lien de téléchargement signé (15 minutes au plus). 409 EXPORT_NON_PRET ou EXPORT_ECHEC,
     * 410 EXPORT_EXPIRE.
     */
    Mono<Lien> lien(UUID exportId);

    /** @param url absolue, ou relative à l'API qui la délivre */
    record Lien(URI url, Instant expireLe) {
    }
}
