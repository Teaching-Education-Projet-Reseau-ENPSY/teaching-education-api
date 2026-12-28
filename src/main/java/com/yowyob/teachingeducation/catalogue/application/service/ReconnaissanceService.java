package com.yowyob.teachingeducation.catalogue.application.service;

import static com.yowyob.teachingeducation.catalogue.application.service.Traductions.traduire;

import com.yowyob.teachingeducation.catalogue.application.evenement.ReconnaissanceDecidee;
import com.yowyob.teachingeducation.catalogue.application.port.in.ReconnaitreCoursUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.out.CoursRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.FichiersPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.JournalPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.ReconnaissanceRepositoryPort;
import com.yowyob.teachingeducation.catalogue.domain.Cours;
import com.yowyob.teachingeducation.catalogue.domain.Reconnaissance;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.securite.UtilisateurCourant;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.BiFunction;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.function.Tuples;

/** Justificatifs et reconnaissance d'un cours public (CU49, CU50). */
@Service
public class ReconnaissanceService implements ReconnaitreCoursUseCase {

    static final String DECIDEE = "catalogue.reconnaissance.decidee";

    private final ContexteRequete contexte;
    private final CoursRepositoryPort cours;
    private final ReconnaissanceRepositoryPort depot;
    private final FichiersPort fichiers;
    private final PublicationEvenements evenements;
    private final JournalPort journal;

    public ReconnaissanceService(ContexteRequete contexte, CoursRepositoryPort cours, ReconnaissanceRepositoryPort depot,
            FichiersPort fichiers, PublicationEvenements evenements, JournalPort journal) {
        this.contexte = contexte;
        this.cours = cours;
        this.depot = depot;
        this.fichiers = fichiers;
        this.evenements = evenements;
        this.journal = journal;
    }

    @Override
    @Transactional
    public Mono<Reconnaissance> deposer(UUID coursId, List<UUID> justificatifs) {
        return traduire(contexte.utilisateur().flatMap(moi -> coursDeAuteur(coursId, moi)
                .map(c -> Reconnaissance.deposer(coursId, moi.id(), justificatifs, Instant.now()))
                .flatMap(r -> Flux.fromIterable(r.justificatifs())
                        .concatMap(f -> fichiers.verifierJustificatif(f, moi.id()))
                        .then(depot.inserer(r)))
                .flatMap(r -> journal.journaliser(moi.id(), "CATALOGUE_RECONNAISSANCE_DEMANDEE", coursId,
                        r.justificatifs().size() + " justificatif(s)").thenReturn(r))));
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<PageReponse<Reconnaissance>> demandes(UUID coursId, PageDemandee page) {
        return traduire(contexte.utilisateur().flatMap(moi -> coursDeAuteur(coursId, moi))
                .flatMap(c -> PageReponse.de(depot.duCours(coursId, page), depot.compterDuCours(coursId), page)));
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<PageReponse<Reconnaissance>> file(Reconnaissance.Etat etat, PageDemandee page) {
        Reconnaissance.Etat retenu = etat == null ? Reconnaissance.Etat.EN_ATTENTE : etat;
        return contexte.administrateurPlateforme()
                .flatMap(admin -> PageReponse.de(depot.parEtat(retenu, page), depot.compterParEtat(retenu), page));
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<Examen> examiner(UUID demandeId) {
        return contexte.administrateurPlateforme().flatMap(admin -> trouver(demandeId))
                .flatMap(r -> Mono.zip(titre(r.coursId()), Flux.fromIterable(r.justificatifs())
                        .concatMap(f -> fichiers.lien(f, null).map(url -> Tuples.of(f, url)))
                        .collectMap(t -> t.getT1(), t -> t.getT2()))
                        .map(t -> new Examen(r, t.getT1(), t.getT2())));
    }

    @Override
    @Transactional
    public Mono<Reconnaissance> accepter(UUID demandeId) {
        return decider(demandeId, (r, admin) -> r.accepter(admin.id(), Instant.now()));
    }

    @Override
    @Transactional
    public Mono<Reconnaissance> refuser(UUID demandeId, String motif) {
        return decider(demandeId, (r, admin) -> r.refuser(motif, admin.id(), Instant.now()));
    }

    private Mono<Reconnaissance> decider(UUID demandeId,
            BiFunction<Reconnaissance, UtilisateurCourant, Reconnaissance> decision) {
        return traduire(contexte.administrateurPlateforme().flatMap(admin -> trouver(demandeId)
                .map(r -> decision.apply(r, admin))
                .flatMap(depot::enregistrerDecision)
                .flatMap(r -> journal.journaliser(admin.id(), "CATALOGUE_RECONNAISSANCE_" + r.etat(), r.coursId(),
                                r.motif() == null ? "" : r.motif())
                        .then(evenements.publier(EvenementAPublier.de(DECIDEE, "reconnaissance-decidee:" + r.id(),
                                null, new ReconnaissanceDecidee(r.id(), r.coursId(), r.auteurId(), r.etat().name(),
                                        r.motif(), r.decideeLe()))))
                        .thenReturn(r))));
    }

    /** Cours PUBLIC de l'auteur connecté ; tout autre cours est introuvable. */
    private Mono<Cours> coursDeAuteur(UUID coursId, UtilisateurCourant moi) {
        return cours.trouverCours(coursId)
                .filter(c -> !c.estDuCampus() && c.estDe(moi.id()))
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Cours introuvable.")));
    }

    private Mono<Reconnaissance> trouver(UUID demandeId) {
        return depot.trouver(demandeId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Demande introuvable.")));
    }

    private Mono<String> titre(UUID coursId) {
        return cours.derniereVersion(coursId).map(VersionCours::titre).defaultIfEmpty("");
    }
}
