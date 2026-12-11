package com.yowyob.teachingeducation.acces.application.service;

import com.yowyob.teachingeducation.acces.application.port.in.VerifierLectureUseCase;
import com.yowyob.teachingeducation.acces.application.port.out.CatalogueUnitesPort;
import com.yowyob.teachingeducation.acces.application.port.out.CompteActifPort;
import com.yowyob.teachingeducation.acces.application.port.out.DroitAccesRepositoryPort;
import com.yowyob.teachingeducation.acces.application.port.out.PhaseCampusPort;
import com.yowyob.teachingeducation.acces.domain.ContexteUtilisateur;
import com.yowyob.teachingeducation.acces.domain.DecisionLecture;
import com.yowyob.teachingeducation.acces.domain.PhaseCampus;
import com.yowyob.teachingeducation.acces.domain.PolitiqueLecture;
import com.yowyob.teachingeducation.acces.domain.UniteRef;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.time.Clock;
import java.util.Optional;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/** « Peut lire ? » pour l'utilisateur connecté. */
@Service
public class LectureService implements VerifierLectureUseCase {

    private static final String INTROUVABLE = "Unité introuvable.";

    private final ContexteRequete contexte;
    private final DroitAccesRepositoryPort droits;
    private final CatalogueUnitesPort unites;
    private final PhaseCampusPort phases;
    private final CompteActifPort comptes;
    private final Clock horloge;

    public LectureService(ContexteRequete contexte, DroitAccesRepositoryPort droits, CatalogueUnitesPort unites,
            PhaseCampusPort phases, CompteActifPort comptes, Clock horloge) {
        this.contexte = contexte;
        this.droits = droits;
        this.unites = unites;
        this.phases = phases;
        this.comptes = comptes;
        this.horloge = horloge;
    }

    @Override
    public Mono<DecisionLecture> verifier(String uniteId) {
        return unites.trouverUnite(uniteId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable(INTROUVABLE)))
                .flatMap(unite -> unite.estCampus() ? dansLeCampus(unite) : horsCampus(unite));
    }

    private Mono<DecisionLecture> dansLeCampus(UniteRef unite) {
        return contexte.institution().flatMap(ctx -> ctx.institutionId().equals(unite.institutionId())
                ? decider(new ContexteUtilisateur(ctx.utilisateurId(), ctx.institutionId()), unite)
                : Mono.error(new Erreurs.RessourceIntrouvable(INTROUVABLE)));
    }

    private Mono<DecisionLecture> horsCampus(UniteRef unite) {
        return contexte.utilisateur()
                .flatMap(moi -> decider(new ContexteUtilisateur(moi.id(), null), unite));
    }

    private Mono<DecisionLecture> decider(ContexteUtilisateur qui, UniteRef unite) {
        Mono<Optional<PhaseCampus>> phase = qui.institutionId() == null
                ? Mono.just(Optional.empty())
                : phases.phaseDe(qui.institutionId().toString()).map(Optional::of).defaultIfEmpty(Optional.empty());
        return Mono.zip(
                        comptes.estActif(qui.utilisateurId()),
                        droits.droitsActifsPourUnite(qui.utilisateurId(), unite.uniteId(), unite.coursId())
                                .collectList(),
                        phase)
                .map(t -> PolitiqueLecture.evaluer(
                        t.getT1(), qui, unite, t.getT2(), t.getT3().orElse(null), horloge.instant()));
    }
}
