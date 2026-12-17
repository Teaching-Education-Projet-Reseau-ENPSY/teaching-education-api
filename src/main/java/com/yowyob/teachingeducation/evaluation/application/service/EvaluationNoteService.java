package com.yowyob.teachingeducation.evaluation.application.service;

import com.yowyob.teachingeducation.evaluation.application.port.in.GererEvaluationsNotesUseCase;
import com.yowyob.teachingeducation.evaluation.application.port.out.EvaluationNoteRepositoryPort;
import com.yowyob.teachingeducation.evaluation.application.port.out.InscriptionsCampusPort;
import com.yowyob.teachingeducation.evaluation.application.port.out.NotificationEvaluationPort;
import com.yowyob.teachingeducation.evaluation.application.port.out.ReglementNotesRepositoryPort;
import com.yowyob.teachingeducation.evaluation.domain.Evaluation;
import com.yowyob.teachingeducation.evaluation.domain.Note;
import com.yowyob.teachingeducation.evaluation.domain.QuestionQuiz;
import com.yowyob.teachingeducation.evaluation.domain.ReglementNotes;
import com.yowyob.teachingeducation.evaluation.domain.TentativeQuiz;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteInstitution;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class EvaluationNoteService implements GererEvaluationsNotesUseCase {

    private final ContexteRequete contexte;
    private final EvaluationNoteRepositoryPort depot;
    private final ReglementNotesRepositoryPort reglements;
    private final ResultatBulletinService resultats;
    private final NotificationEvaluationPort notifications;
    private final InscriptionsCampusPort inscriptions;

    public EvaluationNoteService(
            ContexteRequete contexte,
            EvaluationNoteRepositoryPort depot,
            ReglementNotesRepositoryPort reglements,
            ResultatBulletinService resultats,
            NotificationEvaluationPort notifications,
            InscriptionsCampusPort inscriptions) {
        this.contexte = contexte;
        this.depot = depot;
        this.reglements = reglements;
        this.resultats = resultats;
        this.notifications = notifications;
        this.inscriptions = inscriptions;
    }

    @Override
    public Mono<Evaluation> creerEvaluation(CreerEvaluationCommande commande) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> verifierEnseigne(ctx, commande.matiereId())
                        .then(verifierFenetre(commande))
                        .then(verifierOrigineSiRattrapage(commande, ctx.institutionId()))
                        .then(reglements.trouverDernier(commande.programmeVersionId(), ctx.institutionId())
                                .defaultIfEmpty(ReglementNotes.parDefaut(ctx.institutionId(), commande.programmeVersionId())))
                        .map(reg -> Evaluation.nouvelle(
                                ctx.institutionId(),
                                commande.programmeVersionId(),
                                commande.semestreId(),
                                commande.ueId(),
                                commande.matiereId(),
                                reg.creePar().equals("systeme") ? null : reg.id(),
                                reg.version(),
                                commande.titre(),
                                commande.type(),
                                commande.bareme(),
                                commande.coefficient(),
                                commande.dateEvaluation(),
                                commande.evaluationOrigineId(),
                                commande.nombreMaximalTentatives(),
                                commande.dateOuverture(),
                                commande.dateLimite(),
                                ctx.utilisateurId()))
                        .flatMap(depot::creerEvaluation));
    }

    @Override
    public Mono<PageReponse<Evaluation>> listerEvaluations(UUID matiereId, UUID semestreId, PageDemandee page) {
        return contexte.institution()
                .flatMap(ctx -> PageReponse.de(
                        depot.listerEvaluations(ctx.institutionId(), matiereId, semestreId, page),
                        depot.compterEvaluations(ctx.institutionId(), matiereId, semestreId),
                        page));
    }

    @Override
    public Mono<Evaluation> consulterEvaluation(UUID evaluationId) {
        return contexte.institution()
                .flatMap(ctx -> trouverEvaluationOu404(evaluationId, ctx.institutionId())
                        .filter(eval -> estFormateurOuAdmin(ctx)
                                || eval.statut() != Evaluation.StatutEvaluation.BROUILLON)
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Évaluation introuvable."))));
    }

    @Override
    @Transactional
    public Flux<QuestionQuiz> definirQuestionsQuiz(UUID evaluationId, List<QuestionQuizCommande> questions) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                .flatMapMany(ctx -> trouverEvaluationOu404(evaluationId, ctx.institutionId())
                        .flatMapMany(eval -> verifierEnseigne(ctx, eval.matiereId()).thenMany(Flux.defer(() -> {
                            if (eval.type() != Evaluation.TypeEvaluation.QUIZ) {
                                return Flux.error(new Erreurs.RegleMetier("EVALUATION_NON_QUIZ",
                                        "Seule une évaluation de type QUIZ peut contenir des questions QCM."));
                            }
                            List<QuestionQuiz> aEnregistrer = new ArrayList<>(questions.size());
                            for (int i = 0; i < questions.size(); i++) {
                                QuestionQuizCommande q = questions.get(i);
                                aEnregistrer.add(new QuestionQuiz(UUID.randomUUID(), ctx.institutionId(),
                                        evaluationId, i + 1, q.enonce(), q.options(), q.reponsesCorrectes(), q.points()));
                            }
                            return depot.remplacerQuestionsQuiz(evaluationId, ctx.institutionId(), aEnregistrer);
                        }))));
    }

    @Override
    public Mono<QuizQuestionsVue> listerQuestionsQuiz(UUID evaluationId) {
        return contexte.institution()
                .flatMap(ctx -> trouverEvaluationOu404(evaluationId, ctx.institutionId())
                        .flatMap(eval -> estFormateurOuAdmin(ctx)
                                ? verifierEnseigne(ctx, eval.matiereId()).thenReturn(eval)
                                : verifierQuizOuvertAuxEtudiants(ctx, eval).thenReturn(eval))
                        .thenMany(depot.listerQuestionsQuiz(evaluationId, ctx.institutionId()))
                        .collectList()
                        .map(qs -> new QuizQuestionsVue(!estFormateurOuAdmin(ctx), qs)));
    }

    @Override
    @Transactional
    public Mono<TentativeQuiz> soumettreQuiz(UUID evaluationId, List<ReponseQuizCommande> reponses) {
        return contexte.institution(RoleCampus.ETUDIANT)
                .flatMap(ctx -> trouverEvaluationOu404(evaluationId, ctx.institutionId())
                        .flatMap(eval -> verifierQuizOuvertAuxEtudiants(ctx, eval)
                                .then(verifierTentativesRestantes(eval, ctx))
                                .flatMap(nbTentatives -> depot.listerQuestionsQuiz(evaluationId, ctx.institutionId()).collectList()
                                        .flatMap(questions -> EvaluationErreurs.executer(() -> {
                                            Map<UUID, Set<Integer>> map = reponses.stream()
                                                    .collect(Collectors.toMap(
                                                            ReponseQuizCommande::questionId,
                                                            r -> r.choixIndices() == null ? Set.of() : r.choixIndices(),
                                                            (a, b) -> b));
                                            return TentativeQuiz.autocorriger(
                                                    eval, ctx.utilisateurId(), nbTentatives + 1, questions, map, Instant.now());
                                        })))
                                .flatMap(depot::enregistrerTentativeQuiz)
                                .flatMap(tentative -> enregistrerNoteQuizPubliee(eval, tentative, ctx.utilisateurId())
                                        .thenReturn(tentative))));
    }

    @Override
    @Transactional
    public Flux<Note> saisirNotesBrouillon(UUID evaluationId, List<SaisieNoteCommande> saisies) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                .flatMapMany(ctx -> trouverEvaluationOu404(evaluationId, ctx.institutionId())
                        .flatMapMany(eval -> verifierEnseigne(ctx, eval.matiereId())
                                .thenMany(Flux.fromIterable(saisies)
                                        .concatMap(saisie -> saisirOuMettreAJourBrouillon(
                                                ctx.institutionId(), eval, saisie, ctx.utilisateurId())))));
    }

    @Override
    @Transactional
    public Flux<Note> publierNotes(UUID evaluationId) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                .flatMapMany(ctx -> trouverEvaluationOu404(evaluationId, ctx.institutionId())
                        .flatMapMany(eval -> verifierEnseigne(ctx, eval.matiereId())
                                .then(depot.listerToutesNotesEvaluation(evaluationId, ctx.institutionId()).collectList())
                                .flatMapMany(notes -> {
                                    Instant maintenant = Instant.now();
                                    List<Note> brouillons = notes.stream()
                                            .filter(n -> n.statut() == Note.StatutNote.BROUILLON)
                                            .toList();
                                    if (brouillons.isEmpty()) {
                                        if (eval.statut() == Evaluation.StatutEvaluation.BROUILLON) {
                                            return depot.mettreAJourEvaluation(eval.marquerPubliee())
                                                    .thenMany(Flux.fromIterable(notes));
                                        }
                                        return Flux.fromIterable(notes);
                                    }
                                    Set<String> etudiantsNotifies = new LinkedHashSet<>();
                                    return Flux.fromIterable(brouillons)
                                            .concatMap(b -> {
                                                Note.PublicationNote pub = b.publier(maintenant);
                                                etudiantsNotifies.add(b.etudiantId());
                                                return depot.mettreAJourNote(pub.note())
                                                        .flatMap(saved -> depot.enregistrerVersionNote(pub.versionInitiale())
                                                                .thenReturn(saved));
                                            })
                                            .collectList()
                                            .flatMapMany(publiees -> depot.mettreAJourEvaluation(eval.marquerPubliee())
                                                    .then(Flux.fromIterable(etudiantsNotifies)
                                                            .concatMap(etuId -> resultats.recalculerSilencieuxSiStructureExiste(
                                                                    ctx.institutionId(), etuId,
                                                                    eval.programmeVersionId(), eval.semestreId()))
                                                            .then())
                                                    .then(notifications.notifierNotesPubliees(
                                                            ctx.institutionId(), eval.id(), eval.titre(), etudiantsNotifies))
                                                    .thenMany(Flux.fromIterable(publiees)));
                                })));
    }

    @Override
    @Transactional
    public Mono<Note> corrigerNote(UUID noteId, CorrigerNoteCommande commande) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> depot.trouverNote(noteId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Note introuvable.")))
                        .flatMap(note -> trouverEvaluationOu404(note.evaluationId(), ctx.institutionId())
                                .flatMap(eval -> verifierEnseigne(ctx, eval.matiereId()).thenReturn(eval))
                                .flatMap(eval -> depot.trouverDerniereVersionNote(note.id(), ctx.institutionId())
                                        .map(Note.NoteVersion::id)
                                        .switchIfEmpty(Mono.just(note.id()))
                                        .flatMap(derniereVersionId -> EvaluationErreurs.executer(() -> note.corriger(
                                                commande.valeurBrute(),
                                                commande.statutPresence(),
                                                eval.bareme(),
                                                commande.motif(),
                                                derniereVersionId,
                                                ctx.utilisateurId(),
                                                Instant.now())))
                                        .flatMap(corr -> depot.mettreAJourNote(corr.note())
                                                .flatMap(saved -> depot.enregistrerVersionNote(corr.nouvelleVersion())
                                                        .then(resultats.recalculerSilencieuxSiStructureExiste(
                                                                ctx.institutionId(), saved.etudiantId(),
                                                                eval.programmeVersionId(), eval.semestreId()))
                                                        .then(notifications.notifierNoteCorrigee(
                                                                ctx.institutionId(), eval.id(), saved.etudiantId(), commande.motif()))
                                                        .thenReturn(saved))))));
    }

    @Override
    public Mono<PageReponse<Note>> listerNotes(UUID evaluationId, PageDemandee page) {
        return contexte.institution()
                .flatMap(ctx -> trouverEvaluationOu404(evaluationId, ctx.institutionId())
                        .flatMap(ignored -> {
                            boolean uniquementPubliees = !estFormateurOuAdmin(ctx);
                            String filtreEtudiant = estFormateurOuAdmin(ctx) ? null : ctx.utilisateurId();
                            return PageReponse.de(
                                    depot.listerNotesEvaluation(evaluationId, ctx.institutionId(),
                                            filtreEtudiant, uniquementPubliees, page),
                                    depot.compterNotesEvaluation(evaluationId, ctx.institutionId(),
                                            filtreEtudiant, uniquementPubliees),
                                    page);
                        }));
    }

    @Override
    public Flux<Note.NoteVersion> historiqueNote(UUID noteId) {
        return contexte.institution()
                .flatMapMany(ctx -> depot.trouverNote(noteId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Note introuvable.")))
                        .flatMapMany(note -> {
                            if (!estFormateurOuAdmin(ctx)
                                    && (!note.etudiantId().equals(ctx.utilisateurId()) || !note.estPubliee())) {
                                return Flux.error(new Erreurs.AccesRefuse());
                            }
                            return depot.listerHistoriqueNote(noteId, ctx.institutionId());
                        }));
    }

    /**
     * Une tentative alimente la note tant qu'elle n'est pas publiée. Une note déjà publiée (par le quiz
     * ou par le formateur) n'est jamais corrigée depuis un quiz : seule la correction motivée d'un
     * formateur la modifie (RF-EVA-02).
     */
    private Mono<Void> enregistrerNoteQuizPubliee(Evaluation eval, TentativeQuiz tentative, String etudiantId) {
        Instant maintenant = tentative.soumisLe();
        return depot.trouverNoteEtudiant(eval.id(), etudiantId, eval.institutionId())
                .flatMap(existante -> {
                    if (existante.statut() != Note.StatutNote.BROUILLON) {
                        return Mono.just(false);
                    }
                    Note maj = existante.mettreAJourBrouillon(
                            tentative.noteSurBareme(), Note.StatutPresence.PRESENT, eval.bareme(), etudiantId, maintenant);
                    Note.PublicationNote pub = maj.publier(maintenant);
                    return depot.mettreAJourNote(pub.note())
                            .flatMap(s -> depot.enregistrerVersionNote(pub.versionInitiale()))
                            .thenReturn(true);
                })
                .switchIfEmpty(Mono.defer(() -> {
                    Note brouillon = Note.brouillon(eval.institutionId(), eval, etudiantId,
                            tentative.noteSurBareme(), Note.StatutPresence.PRESENT, etudiantId, maintenant);
                    Note.PublicationNote pub = brouillon.publier(maintenant);
                    return depot.creerNote(pub.note())
                            .flatMap(s -> depot.enregistrerVersionNote(pub.versionInitiale()))
                            .thenReturn(true);
                }))
                .flatMap(noteModifiee -> noteModifiee
                        ? resultats.recalculerSilencieuxSiStructureExiste(
                                eval.institutionId(), etudiantId, eval.programmeVersionId(), eval.semestreId())
                        : Mono.<Void>empty())
                .then();
    }

    private Mono<Note> saisirOuMettreAJourBrouillon(
            UUID institutionId, Evaluation eval, SaisieNoteCommande saisie, String auteurId) {
        Instant maintenant = Instant.now();
        return depot.trouverNoteEtudiant(eval.id(), saisie.etudiantId(), institutionId)
                .flatMap(existante -> EvaluationErreurs.executer(() -> existante.mettreAJourBrouillon(
                        saisie.valeurBrute(), saisie.statutPresence(), eval.bareme(), auteurId, maintenant))
                        .flatMap(depot::mettreAJourNote))
                .switchIfEmpty(Mono.defer(() -> EvaluationErreurs.executer(() -> Note.brouillon(
                        institutionId, eval, saisie.etudiantId(),
                        saisie.valeurBrute(), saisie.statutPresence(), auteurId, maintenant))
                        .flatMap(depot::creerNote)));
    }

    private Mono<Void> verifierOrigineSiRattrapage(CreerEvaluationCommande commande, UUID institutionId) {
        if (commande.type() != Evaluation.TypeEvaluation.RATTRAPAGE) {
            return Mono.empty();
        }
        if (commande.evaluationOrigineId() == null) {
            return Mono.error(new Erreurs.RequeteInvalide("ORIGINE_RATTRAPAGE_MANQUANTE",
                    "Une évaluation de rattrapage doit préciser evaluationOrigineId."));
        }
        return trouverEvaluationOu404(commande.evaluationOrigineId(), institutionId).then();
    }

    private Mono<Void> verifierEnseigne(ContexteInstitution ctx, UUID matiereId) {
        if (ctx.a(RoleCampus.ADMINISTRATEUR)) {
            return Mono.empty();
        }
        return inscriptions.enseigne(ctx.institutionId(), ctx.utilisateurId(), matiereId)
                .filter(Boolean::booleanValue)
                .switchIfEmpty(Mono.error(() -> new Erreurs.AccesRefuse(
                        "MATIERE_NON_ENSEIGNEE", "Vous n'enseignez pas cette matière.")))
                .then();
    }

    private Mono<Void> verifierInscrit(ContexteInstitution ctx, UUID matiereId) {
        return inscriptions.estInscrit(ctx.institutionId(), ctx.utilisateurId(), matiereId)
                .filter(Boolean::booleanValue)
                .switchIfEmpty(Mono.error(() -> new Erreurs.AccesRefuse(
                        "MATIERE_NON_SUIVIE", "Vous n'êtes pas inscrit à cette matière.")))
                .then();
    }

    /** Un étudiant n'accède qu'à un quiz publié de sa matière ; un brouillon lui est introuvable. */
    private Mono<Void> verifierQuizOuvertAuxEtudiants(ContexteInstitution ctx, Evaluation eval) {
        if (eval.type() != Evaluation.TypeEvaluation.QUIZ) {
            return Mono.error(new Erreurs.RegleMetier("EVALUATION_NON_QUIZ",
                    "Cette évaluation n'est pas un quiz autocorrigé."));
        }
        if (eval.statut() == Evaluation.StatutEvaluation.BROUILLON) {
            return Mono.error(new Erreurs.RessourceIntrouvable("Évaluation introuvable."));
        }
        return verifierInscrit(ctx, eval.matiereId());
    }

    private Mono<Integer> verifierTentativesRestantes(Evaluation eval, ContexteInstitution ctx) {
        if (eval.statut() != Evaluation.StatutEvaluation.PUBLIEE) {
            return Mono.error(new Erreurs.Conflit("EVALUATION_NON_OUVERTE",
                    "Ce quiz n'est pas ouvert aux réponses."));
        }
        if (!eval.estDansFenetre(Instant.now())) {
            return Mono.error(new Erreurs.Conflit("QUIZ_HORS_DELAI",
                    "Ce quiz n'est pas ouvert à cette date."));
        }
        return depot.compterTentativesQuiz(eval.id(), ctx.utilisateurId(), ctx.institutionId())
                .flatMap(nb -> nb >= eval.nombreMaximalTentatives()
                        ? Mono.<Integer>error(new Erreurs.Conflit("TENTATIVES_EPUISEES",
                                "Le nombre maximal de tentatives (" + eval.nombreMaximalTentatives() + ") est atteint."))
                        : Mono.just(nb));
    }

    private static Mono<Void> verifierFenetre(CreerEvaluationCommande commande) {
        if (commande.dateOuverture() != null && commande.dateLimite() != null
                && commande.dateOuverture().isAfter(commande.dateLimite())) {
            return Mono.error(new Erreurs.RequeteInvalide("FENETRE_INVALIDE",
                    "La date d'ouverture doit être antérieure ou égale à la date limite."));
        }
        return Mono.empty();
    }

    private Mono<Evaluation> trouverEvaluationOu404(UUID evaluationId, UUID institutionId) {
        return depot.trouverEvaluation(evaluationId, institutionId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Évaluation introuvable.")));
    }

    private static boolean estFormateurOuAdmin(ContexteInstitution ctx) {
        return ctx.aUnDe(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR);
    }
}
