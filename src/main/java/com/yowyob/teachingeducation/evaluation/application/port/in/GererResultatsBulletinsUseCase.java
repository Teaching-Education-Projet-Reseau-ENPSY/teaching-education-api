package com.yowyob.teachingeducation.evaluation.application.port.in;

import com.yowyob.teachingeducation.evaluation.domain.Bulletin;
import com.yowyob.teachingeducation.evaluation.domain.CalculateurMoyennes;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Cas d'utilisation de consultation des notes, calcul des moyennes/crédits et bulletins PDF
 * (RF-EVA-02 : CU23, CU24, CU25).
 */
public interface GererResultatsBulletinsUseCase {

    Mono<CalculateurMoyennes.ResultatSemestre> consulterMesResultats(UUID programmeVersionId, UUID semestreId);

    Mono<CalculateurMoyennes.ResultatSemestre> consulterResultatsEtudiant(
            String etudiantId, UUID programmeVersionId, UUID semestreId);

    Mono<CalculateurMoyennes.ResultatSemestre> recalculer(
            String etudiantId, UUID programmeVersionId, UUID semestreId);

    Mono<Bulletin> genererBulletin(GenererBulletinCommande commande);

    Mono<PageReponse<Bulletin>> listerBulletins(String etudiantId, PageDemandee page);

    /** Lien signé de courte durée vers le PDF du bulletin conservé dans le core FILE. */
    Mono<LienBulletinPdf> telechargerBulletinPdf(UUID bulletinId);

    record LienBulletinPdf(UUID bulletinId, String url, Instant expireLe) {
    }

    record GenererBulletinCommande(String etudiantId, UUID programmeVersionId, UUID semestreId) {
    }
}
