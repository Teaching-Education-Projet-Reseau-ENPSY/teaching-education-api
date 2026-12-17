package com.yowyob.teachingeducation.evaluation.application.port.out;

import com.yowyob.teachingeducation.evaluation.domain.DepotDevoir;
import com.yowyob.teachingeducation.evaluation.domain.Devoir;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Persistance des devoirs, versions de consignes et dépôts, strictement filtrée par institution. */
public interface DevoirRepositoryPort {

    Mono<Devoir> creerDevoir(Devoir devoir);

    Mono<Devoir> mettreAJourDevoir(Devoir devoir);

    Mono<Void> archiverVersionDevoir(Devoir.VersionDevoir version);

    Mono<Devoir> trouverDevoir(UUID devoirId, UUID institutionId);

    Flux<Devoir> listerDevoirs(UUID institutionId, UUID matiereId, boolean uniquementVisiblesEtudiants, PageDemandee page);

    Mono<Long> compterDevoirs(UUID institutionId, UUID matiereId, boolean uniquementVisiblesEtudiants);

    Mono<DepotDevoir> creerDepot(DepotDevoir depot);

    Mono<DepotDevoir> mettreAJourDepot(DepotDevoir depot);

    Mono<DepotDevoir> trouverDepot(UUID depotId, UUID devoirId, UUID institutionId);

    Flux<DepotDevoir> listerDepots(UUID devoirId, UUID institutionId, String etudiantIdOuNull, PageDemandee page);

    Mono<Long> compterDepots(UUID devoirId, UUID institutionId, String etudiantIdOuNull);

    Mono<Integer> compterTentativesEtudiant(UUID devoirId, String etudiantId, UUID institutionId);

    Mono<Void> marquerDepotsPrecedentsRemplaces(UUID devoirId, String etudiantId, UUID institutionId);
}
