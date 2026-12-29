package com.yowyob.teachingeducation.catalogue.application.service;

import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterEtatCoursUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterUnitesUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.out.CoursRepositoryPort;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Unités et état des cours du catalogue pour les autres modules (voir {@link ConsulterUnitesUseCase} et
 * {@link ConsulterEtatCoursUseCase}).
 */
@Service
public class UnitesService implements ConsulterUnitesUseCase, ConsulterEtatCoursUseCase {

    private final CoursRepositoryPort depot;

    public UnitesService(CoursRepositoryPort depot) {
        this.depot = depot;
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<UniteCatalogue> trouverUnite(UUID uniteId) {
        return uniteId == null ? Mono.empty() : depot.unite(uniteId);
    }

    @Override
    @Transactional(readOnly = true)
    public Flux<UniteCatalogue> unitesDuCours(UUID coursId) {
        return coursId == null ? Flux.empty() : depot.unitesDuCours(coursId);
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<EtatCours> etatDuCours(UUID coursId) {
        return coursId == null ? Mono.empty() : depot.etatDuCours(coursId);
    }
}
