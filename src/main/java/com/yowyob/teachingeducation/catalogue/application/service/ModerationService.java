package com.yowyob.teachingeducation.catalogue.application.service;

import static com.yowyob.teachingeducation.catalogue.application.service.Traductions.traduire;

import com.yowyob.teachingeducation.catalogue.application.evenement.CoursPublie;
import com.yowyob.teachingeducation.catalogue.application.evenement.CoursRetire;
import com.yowyob.teachingeducation.catalogue.application.evenement.RevueDecidee;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CoursDetail;
import com.yowyob.teachingeducation.catalogue.application.port.in.ModererCoursUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.out.CoursRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.JournalPort;
import com.yowyob.teachingeducation.catalogue.domain.Cours;
import com.yowyob.teachingeducation.catalogue.domain.Decision;
import com.yowyob.teachingeducation.catalogue.domain.EtatVersion;
import com.yowyob.teachingeducation.catalogue.domain.ResumeCours;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.ErreurApplication;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

/**
 * Publication, refus et retrait d'une version de cours.
 *
 * <p>Chaque décision, dans UNE transaction : (1) transition d'état dans le domaine, (2) enregistrement
 * de l'état seul, (3) événement dans la boîte d'envoi (docs/evenements.md), (4) journal. Si l'une
 * des étapes échoue, rien n'est écrit : un cours n'est jamais « publié sans événement » (M7 et M8
 * n'ouvriraient pas l'offre ni les droits).
 *
 * <p>Les événements ne concernent que les cours PUBLICS : un cours privé campus n'est jamais vendable,
 * et l'abonné de M7 crée une offre pour tout cours annoncé. La validation d'un cours de campus par
 * l'administrateur de l'institution (RF-CTN-02) est donc journalisée, sans événement.
 */
@Service
@Transactional
public class ModerationService implements ModererCoursUseCase {

    static final String PUBLIE = "catalogue.cours.publie";
    static final String RETIRE = "catalogue.cours.retire";
    static final String REVUE_DECIDEE = "catalogue.revue.decidee";

    private final ContexteRequete contexte;
    private final CoursRepositoryPort depot;
    private final PublicationEvenements evenements;
    private final JournalPort journal;

    public ModerationService(ContexteRequete contexte, CoursRepositoryPort depot, PublicationEvenements evenements,
            JournalPort journal) {
        this.contexte = contexte;
        this.depot = depot;
        this.evenements = evenements;
        this.journal = journal;
    }

    // ------------------------------------------------------------------ files

    @Override
    @Transactional(readOnly = true)
    public Mono<PageReponse<ResumeCours>> enRevue(PageDemandee page) {
        return contexte.administrateurPlateforme()
                .then(PageReponse.de(depot.publicsEnRevue(page), depot.compterPublicsEnRevue(), page));
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<PageReponse<ResumeCours>> enRevueDuCampus(PageDemandee page) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR).flatMap(ctx -> PageReponse.de(
                depot.enRevueDeInstitution(ctx.institutionId(), page),
                depot.compterEnRevueDeInstitution(ctx.institutionId()), page));
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<CoursDetail> examiner(UUID coursId) {
        return traduire(decideur(coursId).flatMap(d -> derniere(coursId)
                .filter(v -> v.etat() == EtatVersion.EN_REVUE)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Aucune version en revue.")))
                .map(v -> new CoursDetail(d.cours(), v))));
    }

    // ------------------------------------------------------------------ décisions

    @Override
    public Mono<CoursDetail> publier(UUID coursId) {
        return publier(coursId, null);
    }

    @Override
    public Mono<CoursDetail> publier(UUID coursId, Long revision) {
        return traduire(decideur(coursId).flatMap(d -> derniere(coursId, revision).flatMap(enRevue -> {
            VersionCours publiee = enRevue.publier(Instant.now()); // exige l'état EN_REVUE
            Cours cours = d.cours();
            return remplacerLAncienne(coursId)
                    .then(depot.enregistrerEtat(publiee))
                    .flatMap(p -> annoncer(cours, EvenementAPublier.de(PUBLIE,
                            "cours-publie:" + coursId + ":v" + p.numero(), cours.institutionId(),
                            CoursPublie.de(cours, p))).thenReturn(p))
                    .flatMap(p -> tracer(d, p, Decision.Type.PUBLIEE).thenReturn(p))
                    .flatMap(p -> journal.journaliser(d.acteurId(), "CATALOGUE_COURS_PUBLIE", coursId,
                            "version " + p.numero()).thenReturn(p))
                    .map(p -> new CoursDetail(cours, p));
        })));
    }

    @Override
    public Mono<CoursDetail> refuser(UUID coursId, String motif) {
        return refuser(coursId, motif, null);
    }

    @Override
    public Mono<CoursDetail> refuser(UUID coursId, String motif, Long revision) {
        return traduire(decideur(coursId).flatMap(d -> derniere(coursId, revision).flatMap(enRevue -> {
            VersionCours refusee = enRevue.refuser(motif); // exige EN_REVUE et un motif
            return depot.enregistrerEtat(refusee)
                    .flatMap(r -> tracer(d, r, Decision.Type.REFUSEE).thenReturn(r))
                    .flatMap(r -> journal.journaliser(d.acteurId(), "CATALOGUE_COURS_REFUSE", coursId,
                            "version " + r.numero() + " : " + r.motifDecision()).thenReturn(r))
                    .map(r -> new CoursDetail(d.cours(), r));
        })));
    }

    @Override
    public Mono<CoursDetail> retirer(UUID coursId, String motif) {
        return traduire(decideur(coursId).flatMap(d -> depot.versionPubliee(coursId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Aucune version publiée.")))
                .flatMap(publiee -> {
                    VersionCours retiree = publiee.retirer(motif); // exige PUBLIE et un motif
                    Cours cours = d.cours();
                    return depot.enregistrerEtat(retiree)
                            .flatMap(r -> tracer(d, r, Decision.Type.RETIREE).thenReturn(r))
                            .flatMap(r -> annoncer(cours, EvenementAPublier.de(RETIRE,
                                    "cours-retire:" + coursId + ":v" + r.numero(), cours.institutionId(),
                                    new CoursRetire(coursId, r.numero(), r.motifDecision(), cours.diffusion().name(),
                                            cours.institutionId()))).thenReturn(r))
                            .flatMap(r -> journal.journaliser(d.acteurId(), "CATALOGUE_COURS_RETIRE", coursId,
                                    "version " + r.numero() + " : " + r.motifDecision()).thenReturn(r))
                            .map(r -> new CoursDetail(cours, r));
                })));
    }

    // ------------------------------------------------------------------ interne

    /** Boîte d'envoi, dans la transaction de la décision ; rien pour un cours de campus (voir la classe). */
    private Mono<Void> annoncer(Cours cours, EvenementAPublier evenement) {
        return cours.diffusion().estPublic() ? evenements.publier(evenement).then() : Mono.empty();
    }

    /** L'ancienne version publiée passe à REMPLACEE AVANT la nouvelle (une seule publiée par cours). */
    private Mono<Void> remplacerLAncienne(UUID coursId) {
        return depot.versionPubliee(coursId).flatMap(ancienne -> depot.enregistrerEtat(ancienne.remplacer())).then();
    }

    private Mono<VersionCours> derniere(UUID coursId) {
        return depot.derniereVersion(coursId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Version introuvable.")));
    }

    /** La dernière version, si elle est encore à la révision examinée par le modérateur (TE-08-08). */
    private Mono<VersionCours> derniere(UUID coursId, Long revision) {
        return derniere(coursId).flatMap(v -> revision == null || revision == v.revision() ? Mono.just(v)
                : Mono.error(new Erreurs.Conflit("REVISION_DEPASSEE",
                        "La version a changé depuis votre examen : rechargez-la avant de décider.")));
    }

    /**
     * Historique de revue et événement {@code catalogue.revue.decidee} (notification de l'auteur), dans
     * la transaction de la décision, pour tous les cours.
     */
    private Mono<Void> tracer(Decideur d, VersionCours v, Decision.Type type) {
        Cours cours = d.cours();
        return depot.enregistrerDecision(Decision.de(v, type, d.acteurId()))
                .flatMap(decision -> evenements.publier(EvenementAPublier.de(REVUE_DECIDEE,
                        "revue-decidee:" + decision.id(),
                        cours.institutionId(),
                        new RevueDecidee(cours.id(), v.numero(), type.name(), decision.motif(), cours.auteurId(),
                                cours.institutionId(), v.titre(), decision.decideLe()))))
                .then();
    }

    /**
     * Le cours existe ET l'utilisateur courant peut décider sur lui : administrateur de la plateforme
     * pour un cours public, administrateur de SON institution pour un cours de campus. Sinon le cours
     * est « introuvable » : on ne révèle pas l'existence d'un brouillon à qui ne peut pas le voir.
     */
    private Mono<Decideur> decideur(UUID coursId) {
        return depot.trouverCours(coursId)
                .switchIfEmpty(Mono.error(ModerationService::introuvable))
                .flatMap(cours -> cours.estDuCampus() ? administrateurDuCampus(cours) : administrateurPlateforme(cours));
    }

    private Mono<Decideur> administrateurPlateforme(Cours cours) {
        return contexte.administrateurPlateforme()
                .onErrorMap(ErreurApplication.class, e -> introuvable())
                .map(moi -> new Decideur(cours, moi.id()));
    }

    private Mono<Decideur> administrateurDuCampus(Cours cours) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .onErrorMap(ErreurApplication.class, e -> introuvable())
                .flatMap(ctx -> ctx.institutionId().equals(cours.institutionId())
                        ? Mono.just(new Decideur(cours, ctx.utilisateurId()))
                        : Mono.<Decideur>error(introuvable()));
    }

    private static Erreurs.RessourceIntrouvable introuvable() {
        return new Erreurs.RessourceIntrouvable("Cours introuvable.");
    }

    private record Decideur(Cours cours, String acteurId) {
    }
}
