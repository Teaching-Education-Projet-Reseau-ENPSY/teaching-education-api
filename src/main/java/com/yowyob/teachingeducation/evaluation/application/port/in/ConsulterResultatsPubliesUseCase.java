package com.yowyob.teachingeducation.evaluation.application.port.in;

import com.yowyob.teachingeducation.evaluation.domain.CalculateurMoyennes;
import java.math.BigDecimal;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Contrat M5/M6 : fournit au module {@code catalogue} les résultats publiés d'un étudiant dont
 * dépendent les certificats de réussite.
 */
public interface ConsulterResultatsPubliesUseCase {

    Mono<ResultatCertification> consulterPourCertification(
            UUID institutionId, String etudiantId, UUID programmeVersionId, UUID semestreId);

    record ResultatCertification(
            String etudiantId,
            UUID programmeVersionId,
            UUID semestreId,
            BigDecimal moyenneSemestre,
            boolean nonEvalue,
            int creditsAcquis,
            int creditsTotaux,
            boolean toutesUesValidees,
            CalculateurMoyennes.ResultatSemestre detail) {
    }
}
