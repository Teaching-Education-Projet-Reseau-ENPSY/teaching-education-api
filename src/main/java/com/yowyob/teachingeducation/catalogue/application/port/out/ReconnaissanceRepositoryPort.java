package com.yowyob.teachingeducation.catalogue.application.port.out;

import com.yowyob.teachingeducation.catalogue.domain.Reconnaissance;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Demandes de reconnaissance et leurs justificatifs. Une révision dépassée échoue
 * ({@code OptimisticLockingFailureException}).
 */
public interface ReconnaissanceRepositoryPort {

    /** Crée la demande et ses justificatifs. Une seconde demande en attente viole {@code ux_catalogue_reconnaissance_attente}. */
    Mono<Reconnaissance> inserer(Reconnaissance demande);

    Mono<Reconnaissance> trouver(UUID demandeId);

    /** Décision : état, motif, date et décideur. */
    Mono<Reconnaissance> enregistrerDecision(Reconnaissance demande);

    Flux<Reconnaissance> duCours(UUID coursId, PageDemandee page);

    Mono<Long> compterDuCours(UUID coursId);

    Flux<Reconnaissance> parEtat(Reconnaissance.Etat etat, PageDemandee page);

    Mono<Long> compterParEtat(Reconnaissance.Etat etat);
}
