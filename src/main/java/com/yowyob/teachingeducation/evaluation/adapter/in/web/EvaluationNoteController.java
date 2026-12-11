package com.yowyob.teachingeducation.evaluation.adapter.in.web;

import com.yowyob.teachingeducation.evaluation.application.port.in.GererEvaluationsNotesUseCase;
import com.yowyob.teachingeducation.evaluation.domain.Evaluation;
import com.yowyob.teachingeducation.evaluation.domain.Note;
import com.yowyob.teachingeducation.evaluation.domain.QuestionQuiz;
import com.yowyob.teachingeducation.evaluation.domain.TentativeQuiz;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/evaluation")
@Tag(name = "Évaluation", description = "Évaluations, quiz autocorrigés et notes versionnées (RF-EVA-02)")
public class EvaluationNoteController {

    private final GererEvaluationsNotesUseCase service;

    public EvaluationNoteController(GererEvaluationsNotesUseCase service) {
        this.service = service;
    }

    @PostMapping("/evaluations")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer une évaluation ou un quiz (CU22)")
    public Mono<EvaluationReponse> creerEvaluation(@Valid @RequestBody CreerEvaluationRequete requete) {
        return service.creerEvaluation(new GererEvaluationsNotesUseCase.CreerEvaluationCommande(
                        requete.programmeVersionId(), requete.semestreId(), requete.ueId(), requete.matiereId(),
                        requete.titre(), requete.type(), requete.bareme(), requete.coefficient(),
                        requete.dateEvaluation(), requete.evaluationOrigineId(),
                        requete.nombreMaximalTentatives(), requete.dateOuverture(), requete.dateLimite()))
                .map(EvaluationReponse::de);
    }

    @GetMapping("/evaluations")
    @Operation(summary = "Lister les évaluations de l'institution")
    public Mono<PageReponse<EvaluationReponse>> listerEvaluations(
            @RequestParam(required = false) UUID matiereId,
            @RequestParam(required = false) UUID semestreId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return service.listerEvaluations(matiereId, semestreId, PageDemandee.de(page, taille))
                .map(p -> p.map(EvaluationReponse::de));
    }

    @GetMapping("/evaluations/{evaluationId}")
    @Operation(summary = "Consulter une évaluation")
    public Mono<EvaluationReponse> consulterEvaluation(@PathVariable UUID evaluationId) {
        return service.consulterEvaluation(evaluationId).map(EvaluationReponse::de);
    }

    @PutMapping("/evaluations/{evaluationId}/quiz/questions")
    @Operation(summary = "Définir les questions d'un quiz autocorrigé")
    public Flux<QuestionQuizReponse> definirQuestionsQuiz(
            @PathVariable UUID evaluationId,
            @Valid @RequestBody DefinirQuestionsQuizRequete requete) {
        List<GererEvaluationsNotesUseCase.QuestionQuizCommande> commandes = requete.questions().stream()
                .map(q -> new GererEvaluationsNotesUseCase.QuestionQuizCommande(
                        q.enonce(), q.options(), q.reponsesCorrectes(), q.points()))
                .toList();
        return service.definirQuestionsQuiz(evaluationId, commandes)
                .map(q -> QuestionQuizReponse.de(q, false));
    }

    @GetMapping("/evaluations/{evaluationId}/quiz/questions")
    @Operation(summary = "Consulter les questions d'un quiz (bonnes réponses masquées aux étudiants)")
    public Mono<List<QuestionQuizReponse>> listerQuestionsQuiz(@PathVariable UUID evaluationId) {
        return service.listerQuestionsQuiz(evaluationId)
                .map(vue -> vue.questions().stream()
                        .map(q -> QuestionQuizReponse.de(q, vue.masquerBonnesReponses()))
                        .toList());
    }

    @PostMapping("/evaluations/{evaluationId}/quiz/soumettre")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Soumettre les réponses d'un quiz autocorrigé (étudiant)")
    public Mono<TentativeQuizReponse> soumettreQuiz(
            @PathVariable UUID evaluationId,
            @Valid @RequestBody SoumettreQuizRequete requete) {
        List<GererEvaluationsNotesUseCase.ReponseQuizCommande> reponses = requete.reponses().stream()
                .map(r -> new GererEvaluationsNotesUseCase.ReponseQuizCommande(r.questionId(), r.choixIndices()))
                .toList();
        return service.soumettreQuiz(evaluationId, reponses).map(TentativeQuizReponse::de);
    }

    @PutMapping("/evaluations/{evaluationId}/notes")
    @Operation(summary = "Saisir des notes en brouillon pour une évaluation (CU22)")
    public Flux<NoteReponse> saisirNotes(
            @PathVariable UUID evaluationId,
            @Valid @RequestBody SaisirNotesRequete requete) {
        List<GererEvaluationsNotesUseCase.SaisieNoteCommande> commandes = requete.notes().stream()
                .map(n -> new GererEvaluationsNotesUseCase.SaisieNoteCommande(
                        n.etudiantId(), n.valeurBrute(), n.statutPresence()))
                .toList();
        return service.saisirNotesBrouillon(evaluationId, commandes).map(NoteReponse::de);
    }

    @GetMapping("/evaluations/{evaluationId}/notes")
    @Operation(summary = "Lister les notes d'une évaluation")
    public Mono<PageReponse<NoteReponse>> listerNotes(
            @PathVariable UUID evaluationId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return service.listerNotes(evaluationId, PageDemandee.de(page, taille)).map(p -> p.map(NoteReponse::de));
    }

    @PostMapping("/evaluations/{evaluationId}/notes/publier")
    @Operation(summary = "Publier les notes brouillon, recalculer moyennes/crédits et notifier (CU22, CU23)")
    public Flux<NoteReponse> publierNotes(@PathVariable UUID evaluationId) {
        return service.publierNotes(evaluationId).map(NoteReponse::de);
    }

    @PostMapping("/notes/{noteId}/corriger")
    @Operation(summary = "Corriger une note publiée avec motif obligatoire (crée une nouvelle version, CU22)")
    public Mono<NoteReponse> corrigerNote(
            @PathVariable UUID noteId,
            @Valid @RequestBody CorrigerNoteRequete requete) {
        return service.corrigerNote(noteId, new GererEvaluationsNotesUseCase.CorrigerNoteCommande(
                        requete.valeurBrute(), requete.statutPresence(), requete.motif()))
                .map(NoteReponse::de);
    }

    @GetMapping("/notes/{noteId}/historique")
    @Operation(summary = "Consulter l'historique immuable des versions d'une note")
    public Flux<NoteVersionReponse> historiqueNote(@PathVariable UUID noteId) {
        return service.historiqueNote(noteId).map(NoteVersionReponse::de);
    }

    public record CreerEvaluationRequete(
            @NotNull UUID programmeVersionId,
            @NotNull UUID semestreId,
            @NotNull UUID ueId,
            @NotNull UUID matiereId,
            @NotBlank @Size(max = Evaluation.TITRE_MAX) String titre,
            @NotNull Evaluation.TypeEvaluation type,
            @NotNull @DecimalMin("0.01") BigDecimal bareme,
            @NotNull @DecimalMin("0.0001") BigDecimal coefficient,
            @NotNull Instant dateEvaluation,
            UUID evaluationOrigineId,
            @Min(1) Integer nombreMaximalTentatives,
            Instant dateOuverture,
            Instant dateLimite) {
    }

    public record EvaluationReponse(
            UUID id,
            UUID programmeVersionId,
            UUID semestreId,
            UUID ueId,
            UUID matiereId,
            int reglementVersion,
            String titre,
            String type,
            BigDecimal bareme,
            BigDecimal coefficient,
            Instant dateEvaluation,
            UUID evaluationOrigineId,
            int nombreMaximalTentatives,
            Instant dateOuverture,
            Instant dateLimite,
            String statut,
            String createurId,
            Instant creeLe) {

        static EvaluationReponse de(Evaluation e) {
            return new EvaluationReponse(e.id(), e.programmeVersionId(), e.semestreId(), e.ueId(), e.matiereId(),
                    e.reglementVersion(), e.titre(), e.type().name(), e.bareme(), e.coefficient(),
                    e.dateEvaluation(), e.evaluationOrigineId(), e.nombreMaximalTentatives(), e.dateOuverture(),
                    e.dateLimite(), e.statut().name(), e.createurId(), e.creeLe());
        }
    }

    public record DefinirQuestionsQuizRequete(@NotEmpty @Valid List<QuestionQuizItem> questions) {
    }

    public record QuestionQuizItem(
            @NotBlank @Size(max = 2000) String enonce,
            @NotEmpty List<String> options,
            @NotEmpty Set<Integer> reponsesCorrectes,
            @NotNull @DecimalMin("0.01") BigDecimal points) {
    }

    public record QuestionQuizReponse(
            UUID id,
            int ordre,
            String enonce,
            List<String> options,
            Set<Integer> reponsesCorrectes,
            BigDecimal points) {

        static QuestionQuizReponse de(QuestionQuiz q, boolean masquer) {
            return new QuestionQuizReponse(q.id(), q.ordre(), q.enonce(), q.options(),
                    masquer ? Set.of() : q.reponsesCorrectes(), q.points());
        }
    }

    public record SoumettreQuizRequete(@NotNull @Valid List<ReponseQuizItem> reponses) {
    }

    public record ReponseQuizItem(@NotNull UUID questionId, Set<Integer> choixIndices) {
    }

    public record TentativeQuizReponse(
            UUID id,
            UUID evaluationId,
            String etudiantId,
            BigDecimal scoreObtenu,
            BigDecimal scoreMax,
            BigDecimal noteSurBareme,
            Instant soumisLe) {

        static TentativeQuizReponse de(TentativeQuiz t) {
            return new TentativeQuizReponse(t.id(), t.evaluationId(), t.etudiantId(), t.scoreObtenu(),
                    t.scoreMax(), t.noteSurBareme(), t.soumisLe());
        }
    }

    public record SaisirNotesRequete(@NotEmpty @Valid List<SaisieNoteItem> notes) {
    }

    public record SaisieNoteItem(
            @NotBlank @Size(max = 64) String etudiantId,
            @DecimalMin("0.00") BigDecimal valeurBrute,
            @NotNull Note.StatutPresence statutPresence) {
    }

    public record CorrigerNoteRequete(
            @DecimalMin("0.00") BigDecimal valeurBrute,
            @NotNull Note.StatutPresence statutPresence,
            @NotBlank(message = "Le motif de correction est obligatoire.") @Size(max = 1000) String motif) {
    }

    public record NoteReponse(
            UUID id,
            UUID evaluationId,
            String etudiantId,
            BigDecimal valeurBrute,
            String statutPresence,
            String statut,
            int versionCourante,
            String motifDerniereCorrection,
            String auteurId,
            Instant creeLe,
            Instant publieLe,
            Instant modifieLe) {

        static NoteReponse de(Note n) {
            return new NoteReponse(n.id(), n.evaluationId(), n.etudiantId(), n.valeurBrute(),
                    n.statutPresence().name(), n.statut().name(), n.versionCourante(),
                    n.motifDerniereCorrection(), n.auteurId(), n.creeLe(), n.publieLe(), n.modifieLe());
        }
    }

    public record NoteVersionReponse(
            UUID id,
            UUID noteId,
            int version,
            UUID versionPrecedenteId,
            BigDecimal valeurBrute,
            String statutPresence,
            String motifCorrection,
            String auteurId,
            Instant creeLe) {

        static NoteVersionReponse de(Note.NoteVersion v) {
            return new NoteVersionReponse(v.id(), v.noteId(), v.version(), v.versionPrecedenteId(),
                    v.valeurBrute(), v.statutPresence().name(), v.motifCorrection(), v.auteurId(), v.creeLe());
        }
    }
}
