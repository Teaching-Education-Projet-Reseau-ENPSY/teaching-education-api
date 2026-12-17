package com.yowyob.teachingeducation.evaluation.application.port.out;

import com.yowyob.teachingeducation.evaluation.domain.Evaluation;
import com.yowyob.teachingeducation.evaluation.domain.Note;
import com.yowyob.teachingeducation.evaluation.domain.QuestionQuiz;
import com.yowyob.teachingeducation.evaluation.domain.TentativeQuiz;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Persistance des évaluations, quiz et notes versionnées, strictement filtrée par institution. */
public interface EvaluationNoteRepositoryPort {

    Mono<Evaluation> creerEvaluation(Evaluation evaluation);

    Mono<Evaluation> mettreAJourEvaluation(Evaluation evaluation);

    Mono<Evaluation> trouverEvaluation(UUID evaluationId, UUID institutionId);

    Flux<Evaluation> listerEvaluations(UUID institutionId, UUID matiereId, UUID semestreId, PageDemandee page);

    Mono<Long> compterEvaluations(UUID institutionId, UUID matiereId, UUID semestreId);

    Flux<Evaluation> listerEvaluationsSemestre(UUID institutionId, UUID programmeVersionId, UUID semestreId);

    Flux<QuestionQuiz> remplacerQuestionsQuiz(UUID evaluationId, UUID institutionId, List<QuestionQuiz> questions);

    Flux<QuestionQuiz> listerQuestionsQuiz(UUID evaluationId, UUID institutionId);

    Mono<TentativeQuiz> enregistrerTentativeQuiz(TentativeQuiz tentative);

    Mono<Integer> compterTentativesQuiz(UUID evaluationId, String etudiantId, UUID institutionId);

    Mono<Note> creerNote(Note note);

    Mono<Note> mettreAJourNote(Note note);

    Mono<Note> trouverNote(UUID noteId, UUID institutionId);

    Mono<Note> trouverNoteEtudiant(UUID evaluationId, String etudiantId, UUID institutionId);

    Flux<Note> listerNotesEvaluation(UUID evaluationId, UUID institutionId, String etudiantIdOuNull,
            boolean uniquementPubliees, PageDemandee page);

    Mono<Long> compterNotesEvaluation(UUID evaluationId, UUID institutionId, String etudiantIdOuNull,
            boolean uniquementPubliees);

    Flux<Note> listerToutesNotesEvaluation(UUID evaluationId, UUID institutionId);

    Flux<Note> listerNotesEtudiantPourEvaluations(UUID institutionId, String etudiantId, List<UUID> evaluationIds);

    Mono<Note.NoteVersion> enregistrerVersionNote(Note.NoteVersion version);

    Mono<Note.NoteVersion> trouverDerniereVersionNote(UUID noteId, UUID institutionId);

    Flux<Note.NoteVersion> listerHistoriqueNote(UUID noteId, UUID institutionId);
}
