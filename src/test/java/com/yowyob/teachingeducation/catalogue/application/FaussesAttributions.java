package com.yowyob.teachingeducation.catalogue.application;

import com.yowyob.teachingeducation.catalogue.application.port.out.AttributionsRepositoryPort;
import com.yowyob.teachingeducation.catalogue.domain.Attribution;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Attributions en mémoire, avec l'index unique « une active par cours et co-formateur ». */
final class FaussesAttributions implements AttributionsRepositoryPort {

    final List<Attribution> lignes = new ArrayList<>();

    @Override
    public synchronized Mono<Attribution> inserer(Attribution a) {
        if (lignes.stream().anyMatch(x -> x.active() && x.coursId().equals(a.coursId())
                && x.coFormateurId().equals(a.coFormateurId()))) {
            return Mono.error(new DataIntegrityViolationException("ux_catalogue_attribution_active"));
        }
        lignes.add(a);
        return Mono.just(a);
    }

    @Override
    public synchronized Mono<Attribution> enregistrerRetrait(Attribution a) {
        for (int i = 0; i < lignes.size(); i++) {
            if (lignes.get(i).id().equals(a.id()) && lignes.get(i).active()) {
                lignes.set(i, a);
                return Mono.just(a);
            }
        }
        return Mono.error(new OptimisticLockingFailureException("retirée"));
    }

    @Override
    public Mono<Attribution> active(UUID coursId, String coFormateurId) {
        return Mono.justOrEmpty(lignes.stream().filter(x -> x.active() && x.coursId().equals(coursId)
                && x.coFormateurId().equals(coFormateurId)).findFirst());
    }

    @Override
    public Flux<Attribution> actives(UUID coursId) {
        return Flux.fromStream(lignes.stream().filter(x -> x.active() && x.coursId().equals(coursId)));
    }

    @Override
    public Flux<Attribution> activesDe(String coFormateurId) {
        return Flux.fromStream(lignes.stream().filter(x -> x.active() && x.coFormateurId().equals(coFormateurId)));
    }
}
