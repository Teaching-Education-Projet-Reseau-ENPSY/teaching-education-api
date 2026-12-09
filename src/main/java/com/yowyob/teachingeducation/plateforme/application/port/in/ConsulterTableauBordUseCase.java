package com.yowyob.teachingeducation.plateforme.application.port.in;

import com.yowyob.teachingeducation.plateforme.domain.IndicateursCampus;
import com.yowyob.teachingeducation.plateforme.domain.IndicateursPlateforme;
import reactor.core.publisher.Mono;

public interface ConsulterTableauBordUseCase {

    Mono<IndicateursCampus> campus();

    Mono<IndicateursPlateforme> plateforme();
}
