package com.yowyob.teachingeducation.plateforme.application.port.out;

import com.yowyob.teachingeducation.plateforme.domain.Fichier;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface FichierRepositoryPort {

    Mono<Fichier> enregistrer(Fichier fichier);

    Mono<Fichier> rattacherInstitution(Fichier fichier);

    Mono<Fichier> trouver(UUID fichierId, UUID institutionId);

    Mono<Fichier> trouverPublic(UUID fichierId);

    Mono<Fichier> trouverParKernelFileId(String kernelFileId);

    Flux<Fichier> page(UUID institutionId, String proprietaireId, PageDemandee page);

    Flux<Fichier> pagePublics(String proprietaireId, PageDemandee page);

    Mono<Long> compter(UUID institutionId, String proprietaireId);

    Mono<Long> compterPublics(String proprietaireId);

    Mono<Long> compterTous();
}
