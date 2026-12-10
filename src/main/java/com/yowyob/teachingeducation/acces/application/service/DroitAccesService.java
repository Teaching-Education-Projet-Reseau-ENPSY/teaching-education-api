package com.yowyob.teachingeducation.acces.application.service;

import com.yowyob.teachingeducation.acces.application.port.in.AccorderDroitUseCase;
import com.yowyob.teachingeducation.acces.application.port.in.RevoquerDroitUseCase;
import com.yowyob.teachingeducation.acces.application.port.in.VerifierLectureUseCase;
import com.yowyob.teachingeducation.acces.application.port.out.CatalogueUnitesPort;
import com.yowyob.teachingeducation.acces.application.port.out.CompteActifPort;
import com.yowyob.teachingeducation.acces.application.port.out.DroitAccesRepositoryPort;
import com.yowyob.teachingeducation.acces.application.port.out.PhaseCampusPort;
import com.yowyob.teachingeducation.acces.domain.ContexteUtilisateur;
import com.yowyob.teachingeducation.acces.domain.DecisionLecture;
import com.yowyob.teachingeducation.acces.domain.DroitAcces;
import com.yowyob.teachingeducation.acces.domain.OrigineDroit;
import com.yowyob.teachingeducation.acces.domain.PhaseCampus;
import com.yowyob.teachingeducation.acces.domain.PolitiqueLecture;
import com.yowyob.teachingeducation.acces.domain.UniteInconnueException;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class DroitAccesService implements AccorderDroitUseCase, RevoquerDroitUseCase, VerifierLectureUseCase {

    private final DroitAccesRepositoryPort droits;
    private final CatalogueUnitesPort unites;
    private final PhaseCampusPort phases;
    private final CompteActifPort comptes;
    private final Clock horloge;

    public DroitAccesService(
            DroitAccesRepositoryPort droits,
            CatalogueUnitesPort unites,
            PhaseCampusPort phases,
            CompteActifPort comptes,
            Clock horloge) {
        this.droits = droits;
        this.unites = unites;
        this.phases = phases;
        this.comptes = comptes;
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
    public Mono<Long> revoquerParReference(OrigineDroit origine, String referenceOrigine, String motif) {
        return revoquer(droits.trouverActifsParReference(origine, referenceOrigine), motif);
    }

    @Override
    public Mono<Long> revoquerTousLesDroits(String utilisateurId, String motif) {
        return revoquer(droits.droitsActifsDe(utilisateurId), motif);
    }

    private Mono<Long> revoquer(Flux<DroitAcces> actifs, String motif) {
        return actifs
                .map(d -> d.revoquer(motif))
                .concatMap(droits::mettreAJour)
                .count();
    }

    @Override
    public Mono<DecisionLecture> verifier(ContexteUtilisateur contexte, String uniteId) {
        return unites.trouverUnite(uniteId)
                .switchIfEmpty(Mono.error(() -> new UniteInconnueException(uniteId)))
                .flatMap(unite -> Mono.zip(
                                comptes.estActif(contexte.utilisateurId()),
                                droits.droitsActifsPourUnite(contexte.utilisateurId(), unite.uniteId(), unite.coursId())
                                        .collectList(),
                                phaseDe(contexte))
                        .map(t -> PolitiqueLecture.evaluer(
                                t.getT1(), contexte, unite, t.getT2(), t.getT3().orElse(null), horloge.instant())));
    }

    private Mono<Optional<PhaseCampus>> phaseDe(ContexteUtilisateur contexte) {
        if (contexte.institutionId() == null) {
            return Mono.just(Optional.empty());
        }
        return phases.phaseDe(contexte.institutionId()).map(Optional::of).defaultIfEmpty(Optional.empty());
    }
}
