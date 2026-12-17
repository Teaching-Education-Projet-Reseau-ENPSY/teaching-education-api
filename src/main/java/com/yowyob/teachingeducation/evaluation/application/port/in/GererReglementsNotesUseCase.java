package com.yowyob.teachingeducation.evaluation.application.port.in;

import com.yowyob.teachingeducation.evaluation.domain.ReglementNotes;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.math.BigDecimal;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Gestion des règlements de notes versionnés par version de programme.
 */
public interface GererReglementsNotesUseCase {

    Mono<ReglementNotes> creerVersion(CreerReglementCommande commande);

    Mono<PageReponse<ReglementNotes>> listerVersions(UUID programmeVersionId, PageDemandee page);

    Mono<ReglementNotes> consulter(UUID reglementId);

    record CreerReglementCommande(
            UUID programmeVersionId,
            BigDecimal seuilValidation,
            Boolean compensationAutorisee,
            ReglementNotes.RegleRattrapage regleRattrapage,
            Boolean absenceNonJustifieeVautZero) {
    }
}
