package com.yowyob.teachingeducation.catalogue.application;

import com.yowyob.teachingeducation.catalogue.application.port.out.ReconnaissanceRepositoryPort;
import com.yowyob.teachingeducation.catalogue.domain.Reconnaissance;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Demandes de reconnaissance en mémoire : une seule en attente par cours, verrou optimiste. */
final class FaussesReconnaissances implements ReconnaissanceRepositoryPort {

    private final Map<UUID, Reconnaissance> demandes = new LinkedHashMap<>();

    @Override
    public Mono<Reconnaissance> inserer(Reconnaissance r) {
        if (demandes.values().stream().anyMatch(d -> d.coursId().equals(r.coursId())
                && d.etat() == Reconnaissance.Etat.EN_ATTENTE)) {
            return Mono.error(new DataIntegrityViolationException("ux_catalogue_reconnaissance_attente"));
        }
        Reconnaissance enregistree = revision(r, 1);
        demandes.put(r.id(), enregistree);
        return Mono.just(enregistree);
    }

    @Override
    public Mono<Reconnaissance> trouver(UUID demandeId) {
        return Mono.justOrEmpty(demandes.get(demandeId));
    }

    @Override
    public Mono<Reconnaissance> enregistrerDecision(Reconnaissance r) {
        Reconnaissance existante = demandes.get(r.id());
        if (existante == null || existante.revision() != r.revision()) {
            return Mono.error(new OptimisticLockingFailureException("révision dépassée"));
        }
        Reconnaissance maj = revision(r, r.revision() + 1);
        demandes.put(r.id(), maj);
        return Mono.just(maj);
    }

    @Override
    public Flux<Reconnaissance> duCours(UUID coursId, PageDemandee page) {
        return Flux.fromStream(demandes.values().stream().filter(d -> d.coursId().equals(coursId))
                .sorted(Comparator.comparing(Reconnaissance::deposeeLe).reversed())
                .skip(page.decalage()).limit(page.taille()));
    }

    @Override
    public Mono<Long> compterDuCours(UUID coursId) {
        return Mono.just(demandes.values().stream().filter(d -> d.coursId().equals(coursId)).count());
    }

    @Override
    public Flux<Reconnaissance> parEtat(Reconnaissance.Etat etat, PageDemandee page) {
        return Flux.fromStream(demandes.values().stream().filter(d -> d.etat() == etat)
                .sorted(Comparator.comparing(Reconnaissance::deposeeLe)).skip(page.decalage()).limit(page.taille()));
    }

    @Override
    public Mono<Long> compterParEtat(Reconnaissance.Etat etat) {
        return Mono.just(demandes.values().stream().filter(d -> d.etat() == etat).count());
    }

    private static Reconnaissance revision(Reconnaissance r, long revision) {
        return new Reconnaissance(r.id(), r.coursId(), r.auteurId(), r.etat(), r.motif(), r.deposeeLe(), r.decideeLe(),
                r.decideurId(), r.justificatifs(), revision);
    }
}
