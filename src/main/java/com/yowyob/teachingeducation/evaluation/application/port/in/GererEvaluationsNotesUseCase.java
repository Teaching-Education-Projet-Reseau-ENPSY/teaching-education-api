package com.yowyob.teachingeducation.evaluation.application.port.in;

import com.yowyob.teachingeducation.evaluation.domain.Evaluation;
import com.yowyob.teachingeducation.evaluation.domain.Note;
import com.yowyob.teachingeducation.evaluation.domain.QuestionQuiz;
import com.yowyob.teachingeducation.evaluation.domain.TentativeQuiz;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Cas d'utilisation des évaluations, quiz autocorrigés et notes versionnées (RF-EVA-02 : CU22).
 */
public interface GererEvaluationsNotesUseCase {

    Mono<Evaluation> creerEvaluation(CreerEvaluationCommande commande);

    Mono<PageReponse<Evaluation>> listerEvaluations(UUID matiereId, UUID semestreId, PageDemandee page);

    Mono<Evaluation> consulterEvaluation(UUID evaluationId);

    Flux<QuestionQuiz> definirQuestionsQuiz(UUID evaluationId, List<QuestionQuizCommande> questions);

    Mono<QuizQuestionsVue> listerQuestionsQuiz(UUID evaluationId);

    Mono<TentativeQuiz> soumettreQuiz(UUID evaluationId, List<ReponseQuizCommande> reponses);

    Flux<Note> saisirNotesBrouillon(UUID evaluationId, List<SaisieNoteCommande> notes);

    Flux<Note> publierNotes(UUID evaluationId);

    Mono<Note> corrigerNote(UUID noteId, CorrigerNoteCommande commande);

    Mono<PageReponse<Note>> listerNotes(UUID evaluationId, PageDemandee page);

    Flux<Note.NoteVersion> historiqueNote(UUID noteId);

    record CreerEvaluationCommande(
            UUID programmeVersionId,
            UUID semestreId,
            UUID ueId,
            UUID matiereId,
            String titre,
            Evaluation.TypeEvaluation type,
            BigDecimal bareme,
            BigDecimal coefficient,
            Instant dateEvaluation,
            UUID evaluationOrigineId,
            Integer nombreMaximalTentatives,
            Instant dateOuverture,
            Instant dateLimite) {
    }

    record QuestionQuizCommande(
            String enonce,
            List<String> options,
            Set<Integer> reponsesCorrectes,
            BigDecimal points) {
    }

    record QuizQuestionsVue(boolean masquerBonnesReponses, List<QuestionQuiz> questions) {
    }

    record ReponseQuizCommande(UUID questionId, Set<Integer> choixIndices) {
    }

    record SaisieNoteCommande(String etudiantId, BigDecimal valeurBrute, Note.StatutPresence statutPresence) {
    }

    record CorrigerNoteCommande(BigDecimal valeurBrute, Note.StatutPresence statutPresence, String motif) {
    }
}
