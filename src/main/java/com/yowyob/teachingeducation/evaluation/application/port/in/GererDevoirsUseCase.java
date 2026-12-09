package com.yowyob.teachingeducation.evaluation.application.port.in;

import com.yowyob.teachingeducation.evaluation.domain.DepotDevoir;
import com.yowyob.teachingeducation.evaluation.domain.Devoir;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Cas d'utilisation des devoirs et dépôts (RF-EVA-01 : CU19, CU20, CU21).
 */
public interface GererDevoirsUseCase {

    Mono<Devoir> creer(CreerDevoirCommande commande);

    Mono<Devoir> modifier(UUID devoirId, ModifierDevoirCommande commande);

    Mono<Devoir> publier(UUID devoirId);

    Mono<Devoir> fermer(UUID devoirId);

    Mono<PageReponse<Devoir>> lister(UUID matiereId, PageDemandee page);

    Mono<Devoir> consulter(UUID devoirId);

    Mono<DepotDevoir> deposer(UUID devoirId, DeposerDevoirCommande commande);

    Mono<PageReponse<DepotDevoir>> listerDepots(UUID devoirId, PageDemandee page);

    Mono<DepotDevoir> corrigerDepot(UUID devoirId, UUID depotId, String commentaire);

    record CreerDevoirCommande(
            UUID matiereId,
            String titre,
            String consignes,
            Instant dateLimite,
            Long tailleMaxOctets,
            String typesAutorises) {
    }

    record ModifierDevoirCommande(
            String titre,
            String consignes,
            Instant dateLimite,
            Long tailleMaxOctets,
            String typesAutorises) {
    }

    record DeposerDevoirCommande(
            String contenuTexte,
            String fichierId,
            String nomFichier,
            String typeFichier,
            Long tailleOctets) {
    }
}
