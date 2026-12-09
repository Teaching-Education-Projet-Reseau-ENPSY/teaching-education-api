package com.yowyob.teachingeducation.plateforme.application.port.in;

import com.yowyob.teachingeducation.plateforme.domain.ActionJournal;
import com.yowyob.teachingeducation.plateforme.domain.ParametrePlateforme;
import com.yowyob.teachingeducation.plateforme.domain.Suspension;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface AdministrerPlateformeUseCase {

    Mono<Suspension> suspendre(String utilisateurId, String motif);

    Mono<Suspension> leverSuspension(UUID suspensionId);

    Mono<PageReponse<Suspension>> listerSuspensions(PageDemandee page, boolean activesSeulement);

    Mono<ParametrePlateforme> enregistrerParametre(String cle, String valeur);

    Mono<PageReponse<ParametrePlateforme>> listerParametres(PageDemandee page);

    Mono<PageReponse<ActionJournal>> journal(PageDemandee page);
}
