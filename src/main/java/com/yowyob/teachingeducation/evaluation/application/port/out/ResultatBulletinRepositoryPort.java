package com.yowyob.teachingeducation.evaluation.application.port.out;

import com.yowyob.teachingeducation.evaluation.domain.Bulletin;
import com.yowyob.teachingeducation.evaluation.domain.CalculateurMoyennes;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Persistance des clichés de calcul et des bulletins PDF, strictement filtrée par institution. */
public interface ResultatBulletinRepositoryPort {

    Mono<CalculateurMoyennes.ResultatSemestre> enregistrerResultat(CalculateurMoyennes.ResultatSemestre resultat);

    Mono<CalculateurMoyennes.ResultatSemestre> trouverResultat(UUID calculId, UUID institutionId);

    Mono<CalculateurMoyennes.ResultatSemestre> trouverDernierResultat(
            UUID institutionId, String etudiantId, UUID programmeVersionId, UUID semestreId);

    /** Dernier résultat enregistré de chaque étudiant sur le semestre. */
    Flux<CalculateurMoyennes.ResultatSemestre> listerDerniersResultatsSemestre(
            UUID institutionId, UUID programmeVersionId, UUID semestreId);

    Mono<Bulletin> creerBulletin(Bulletin bulletin);

    Mono<Bulletin> mettreAJourBulletin(Bulletin bulletin);

    Mono<Bulletin> trouverBulletin(UUID bulletinId, UUID institutionId);

    Mono<Bulletin> trouverBulletinActif(UUID institutionId, String etudiantId, UUID semestreId);

    Flux<Bulletin> listerBulletins(UUID institutionId, String etudiantIdOuNull, PageDemandee page);

    Mono<Long> compterBulletins(UUID institutionId, String etudiantIdOuNull);
}
