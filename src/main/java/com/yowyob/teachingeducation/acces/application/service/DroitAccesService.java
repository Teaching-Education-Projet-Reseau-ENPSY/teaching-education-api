package com.yowyob.teachingeducation.acces.application.service;

import com.yowyob.teachingeducation.acces.application.port.in.AccorderDroitUseCase;
import com.yowyob.teachingeducation.acces.application.port.in.RevoquerDroitUseCase;
import com.yowyob.teachingeducation.acces.application.port.in.SuspendreDroitUseCase;
import com.yowyob.teachingeducation.acces.application.port.out.DroitAccesRepositoryPort;
import com.yowyob.teachingeducation.acces.domain.DroitAcces;
import com.yowyob.teachingeducation.acces.domain.OrigineDroit;
import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Écritures sur les droits. Aucun contrôle de l'utilisateur courant : appelé par les événements. */
@Service
public class DroitAccesService implements AccorderDroitUseCase, RevoquerDroitUseCase, SuspendreDroitUseCase {

    private final DroitAccesRepositoryPort droits;
    private final PublicationEvenements evenements;
    private final Clock horloge;

    public DroitAccesService(DroitAccesRepositoryPort droits, PublicationEvenements evenements, Clock horloge) {
        this.droits = droits;
        this.evenements = evenements;
        this.horloge = horloge;
    }

    @Override
    public Mono<DroitAcces> accorder(AccorderDroitCommande c) {
        Instant debut = c.debut() != null ? c.debut() : horloge.instant();
        return droits.trouverIdempotent(c.utilisateurId(), c.cibleType(), c.cibleId(), c.origine(), c.referenceOrigine())
                .switchIfEmpty(Mono.defer(() -> droits.enregistrer(DroitAcces.accorder(
                        c.utilisateurId(), c.cibleType(), c.cibleId(), c.institutionId(),
                        c.origine(), c.referenceOrigine(), debut, c.fin()))));
    }

    @Override
    @Transactional
    public Mono<Long> revoquerParReference(OrigineDroit origine, String referenceOrigine, String motif) {
        return revoquer(droits.nonRevoquesParReference(origine, referenceOrigine), motif);
    }

    @Override
    @Transactional
    public Mono<Long> revoquerParReferenceEtCibles(OrigineDroit origine, String referenceOrigine,
            Collection<Cible> cibles, String motif) {
        Set<Cible> visees = Set.copyOf(cibles);
        return revoquer(droits.nonRevoquesParReference(origine, referenceOrigine)
                .filter(d -> visees.contains(new Cible(d.cibleType(), d.cibleId()))), motif);
    }

    @Override
    @Transactional
    public Mono<Long> revoquerTousLesDroits(String utilisateurId, String motif) {
        return revoquer(droits.nonRevoquesDe(utilisateurId), motif);
    }

    @Override
    @Transactional
    public Mono<Long> suspendreParReference(OrigineDroit origine, String referenceOrigine) {
        return changer(droits.nonRevoquesParReference(origine, referenceOrigine), DroitAcces::suspendre);
    }

    @Override
    @Transactional
    public Mono<Long> reactiverParReference(OrigineDroit origine, String referenceOrigine) {
        return changer(droits.nonRevoquesParReference(origine, referenceOrigine), DroitAcces::reactiver);
    }

    private Mono<Long> changer(Flux<DroitAcces> source, UnaryOperator<DroitAcces> transition) {
        // La liste est lue en entier avant d'écrire : une seule connexion dans la transaction.
        return source.collectList()
                .flatMapMany(Flux::fromIterable)
                .filter(d -> transition.apply(d).etat() != d.etat())
                .concatMap(d -> droits.mettreAJour(transition.apply(d)))
                .count();
    }

    private Mono<Long> revoquer(Flux<DroitAcces> source, String motif) {
        return source.collectList()
                .flatMapMany(Flux::fromIterable)
                .concatMap(d -> droits.mettreAJour(d.revoquer(motif))
                        .flatMap(r -> evenements.publier(EvenementAPublier.de(
                                        "acces.droit.revoque",
                                        "droit-revoque:" + r.id(),
                                        r.institutionId(),
                                        new DroitRevoque(r.id(), r.utilisateurId(), motif)))
                                .thenReturn(r)))
                .count();
    }

    /** Charge de {@code acces.droit.revoque}. */
    public record DroitRevoque(UUID droitId, String apprenantId, String motif) {
    }
}
