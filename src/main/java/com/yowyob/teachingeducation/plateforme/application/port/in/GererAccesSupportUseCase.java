package com.yowyob.teachingeducation.plateforme.application.port.in;

import com.yowyob.teachingeducation.plateforme.domain.AccesSupport;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface GererAccesSupportUseCase {

    Mono<AccesSupport> demander(UUID institutionId, String motif, boolean notesAutorisees, boolean copiesAutorisees,
            String adresseIp);

    Mono<AccesSupport> accepter(UUID accesId, String adresseIp);

    Mono<AccesSupport> refuser(UUID accesId, String adresseIp);

    Mono<AccesSupport> fermer(UUID accesId, String adresseIp);

    Mono<PageReponse<AccesSupport>> lister(PageDemandee page);

    Mono<PageReponse<AccesSupport>> listerMesDemandes(PageDemandee page);

    Mono<Void> expirerEchus();
}
