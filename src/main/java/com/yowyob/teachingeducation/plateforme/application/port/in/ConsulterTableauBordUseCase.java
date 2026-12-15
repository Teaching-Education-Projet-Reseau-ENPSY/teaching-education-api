package com.yowyob.teachingeducation.plateforme.application.port.in;

import com.yowyob.teachingeducation.plateforme.domain.IndicateursCampus;
import com.yowyob.teachingeducation.plateforme.domain.IndicateursPlateforme;
import com.yowyob.teachingeducation.plateforme.domain.IndicateursVendeur;
import java.time.Instant;
import reactor.core.publisher.Mono;

public interface ConsulterTableauBordUseCase {

    Mono<IndicateursCampus> campus(Instant debut, Instant fin);

    Mono<IndicateursVendeur> vendeur(Instant debut, Instant fin);

    Mono<IndicateursPlateforme> plateforme();
}
