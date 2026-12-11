package com.yowyob.teachingeducation.plateforme.application.port.in;

import com.yowyob.teachingeducation.plateforme.domain.ActionJournal;
import com.yowyob.teachingeducation.plateforme.domain.CleParametre;
import com.yowyob.teachingeducation.plateforme.domain.FiltreJournal;
import com.yowyob.teachingeducation.plateforme.domain.NotificationMetier;
import com.yowyob.teachingeducation.plateforme.domain.ParametrePlateforme;
import com.yowyob.teachingeducation.plateforme.domain.Suspension;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface AdministrerPlateformeUseCase {

    Mono<Suspension> suspendre(String utilisateurId, String motif, String adresseIp);

    Mono<Suspension> leverSuspension(UUID suspensionId, String adresseIp);

    Mono<PageReponse<Suspension>> listerSuspensions(PageDemandee page, boolean activesSeulement);

    Mono<ParametrePlateforme> enregistrerParametre(CleParametre cle, String valeur, Instant effetLe, String adresseIp);

    Mono<PageReponse<ParametrePlateforme>> listerParametres(PageDemandee page);

    Mono<PageReponse<ActionJournal>> journal(FiltreJournal filtre, PageDemandee page);

    Mono<PageReponse<NotificationMetier>> notificationsEnEchec(PageDemandee page);
}
