package com.yowyob.teachingeducation.evaluation.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.evaluation.application.port.out.EvaluationNoteRepositoryPort;
import com.yowyob.teachingeducation.evaluation.domain.Evaluation;
import com.yowyob.teachingeducation.evaluation.domain.Note;
import com.yowyob.teachingeducation.evaluation.domain.QuestionQuiz;
import com.yowyob.teachingeducation.evaluation.domain.TentativeQuiz;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Repository
class EvaluationNoteRepositoryAdapter implements EvaluationNoteRepositoryPort {

    private static final TypeReference<List<String>> LISTE_STRINGS = new TypeReference<>() {};
    private static final TypeReference<Set<Integer>> SET_ENTIERS = new TypeReference<>() {};

    private final R2dbcEntityTemplate template;
    private final ObjectMapper json;

    EvaluationNoteRepositoryAdapter(R2dbcEntityTemplate template, ObjectMapper json) {
        this.template = template;
        this.json = json;
    }

    private static Criteria dans(UUID institutionId) {
        return where("institution_id").is(institutionId);
    }

    @Override
    public Mono<Evaluation> creerEvaluation(Evaluation eval) {
        return template.insert(versEntite(eval)).map(EvaluationNoteRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Evaluation> mettreAJourEvaluation(Evaluation eval) {
        return template.update(versEntite(eval)).map(EvaluationNoteRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Evaluation> trouverEvaluation(UUID evaluationId, UUID institutionId) {
        return template.selectOne(query(dans(institutionId).and("id").is(evaluationId)), EvaluationEntity.class)
                .map(EvaluationNoteRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<Evaluation> listerEvaluations(UUID institutionId, UUID matiereId, UUID semestreId, PageDemandee page) {
        return template.select(EvaluationEntity.class)
                .matching(query(critereEvaluations(institutionId, matiereId, semestreId))
                        .sort(Sort.by(Sort.Order.desc("date_evaluation"), Sort.Order.asc("id")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(EvaluationNoteRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compterEvaluations(UUID institutionId, UUID matiereId, UUID semestreId) {
        return template.count(query(critereEvaluations(institutionId, matiereId, semestreId)), EvaluationEntity.class);
    }

    @Override
    public Flux<Evaluation> listerEvaluationsSemestre(UUID institutionId, UUID programmeVersionId, UUID semestreId) {
        return template.select(EvaluationEntity.class)
                .matching(query(dans(institutionId)
                        .and("programme_version_id").is(programmeVersionId)
                        .and("semestre_id").is(semestreId)))
                .all()
                .map(EvaluationNoteRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<QuestionQuiz> remplacerQuestionsQuiz(UUID evaluationId, UUID institutionId, List<QuestionQuiz> questions) {
        return template.delete(query(dans(institutionId).and("evaluation_id").is(evaluationId)), QuizQuestionEntity.class)
                .thenMany(Flux.fromIterable(questions))
                .concatMap(q -> template.insert(new QuizQuestionEntity(
                        q.id(), q.institutionId(), q.evaluationId(), q.ordre(), q.enonce(),
                        json.writeValueAsString(q.options()),
                        json.writeValueAsString(q.reponsesCorrectes()),
                        q.points())))
                .map(this::versQuestionDomaine);
    }

    @Override
    public Flux<QuestionQuiz> listerQuestionsQuiz(UUID evaluationId, UUID institutionId) {
        return template.select(QuizQuestionEntity.class)
                .matching(query(dans(institutionId).and("evaluation_id").is(evaluationId))
                        .sort(Sort.by(Sort.Order.asc("ordre"))))
                .all()
                .map(this::versQuestionDomaine);
    }

    @Override
    public Mono<TentativeQuiz> enregistrerTentativeQuiz(TentativeQuiz tentative) {
        return template.insert(new QuizTentativeEntity(
                        tentative.id(), tentative.institutionId(), tentative.evaluationId(), tentative.etudiantId(),
                        tentative.numeroTentative(),
                        json.writeValueAsString(tentative.reponses()),
                        tentative.scoreObtenu(), tentative.scoreMax(), tentative.noteSurBareme(), tentative.soumisLe()))
                .thenReturn(tentative);
    }

    @Override
    public Mono<Integer> compterTentativesQuiz(UUID evaluationId, String etudiantId, UUID institutionId) {
        return template.count(query(dans(institutionId)
                        .and("evaluation_id").is(evaluationId)
                        .and("etudiant_id").is(etudiantId)), QuizTentativeEntity.class)
                .map(Long::intValue);
    }

    @Override
    public Mono<Note> creerNote(Note note) {
        return template.insert(versEntite(note)).map(EvaluationNoteRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Note> mettreAJourNote(Note note) {
        return template.update(versEntite(note)).map(EvaluationNoteRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Note> trouverNote(UUID noteId, UUID institutionId) {
        return template.selectOne(query(dans(institutionId).and("id").is(noteId)), NoteEntity.class)
                .map(EvaluationNoteRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Note> trouverNoteEtudiant(UUID evaluationId, String etudiantId, UUID institutionId) {
        return template.selectOne(query(dans(institutionId)
                        .and("evaluation_id").is(evaluationId)
                        .and("etudiant_id").is(etudiantId)), NoteEntity.class)
                .map(EvaluationNoteRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<Note> listerNotesEvaluation(UUID evaluationId, UUID institutionId, String etudiantIdOuNull,
            boolean uniquementPubliees, PageDemandee page) {
        return template.select(NoteEntity.class)
                .matching(query(critereNotes(evaluationId, institutionId, etudiantIdOuNull, uniquementPubliees))
                        .sort(Sort.by(Sort.Order.asc("etudiant_id")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(EvaluationNoteRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compterNotesEvaluation(UUID evaluationId, UUID institutionId, String etudiantIdOuNull,
            boolean uniquementPubliees) {
        return template.count(query(critereNotes(evaluationId, institutionId, etudiantIdOuNull, uniquementPubliees)),
                NoteEntity.class);
    }

    @Override
    public Flux<Note> listerToutesNotesEvaluation(UUID evaluationId, UUID institutionId) {
        return template.select(NoteEntity.class)
                .matching(query(dans(institutionId).and("evaluation_id").is(evaluationId)))
                .all()
                .map(EvaluationNoteRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<Note> listerNotesEtudiantPourEvaluations(UUID institutionId, String etudiantId, List<UUID> evaluationIds) {
        if (evaluationIds.isEmpty()) {
            return Flux.empty();
        }
        return template.select(NoteEntity.class)
                .matching(query(dans(institutionId)
                        .and("etudiant_id").is(etudiantId)
                        .and("evaluation_id").in(evaluationIds)))
                .all()
                .map(EvaluationNoteRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Note.NoteVersion> enregistrerVersionNote(Note.NoteVersion v) {
        return template.insert(new NoteVersionEntity(v.id(), v.institutionId(), v.noteId(), v.version(),
                        v.versionPrecedenteId(), v.valeurBrute(), v.statutPresence().name(),
                        v.motifCorrection(), v.auteurId(), v.creeLe()))
                .map(EvaluationNoteRepositoryAdapter::versVersionDomaine);
    }

    @Override
    public Mono<Note.NoteVersion> trouverDerniereVersionNote(UUID noteId, UUID institutionId) {
        return template.select(NoteVersionEntity.class)
                .matching(query(dans(institutionId).and("note_id").is(noteId))
                        .sort(Sort.by(Sort.Order.desc("version")))
                        .limit(1))
                .first()
                .map(EvaluationNoteRepositoryAdapter::versVersionDomaine);
    }

    @Override
    public Flux<Note.NoteVersion> listerHistoriqueNote(UUID noteId, UUID institutionId) {
        return template.select(NoteVersionEntity.class)
                .matching(query(dans(institutionId).and("note_id").is(noteId))
                        .sort(Sort.by(Sort.Order.asc("version"))))
                .all()
                .map(EvaluationNoteRepositoryAdapter::versVersionDomaine);
    }

    private static Criteria critereEvaluations(UUID institutionId, UUID matiereId, UUID semestreId) {
        Criteria c = dans(institutionId);
        if (matiereId != null) {
            c = c.and("matiere_id").is(matiereId);
        }
        if (semestreId != null) {
            c = c.and("semestre_id").is(semestreId);
        }
        return c;
    }

    private static Criteria critereNotes(UUID evaluationId, UUID institutionId, String etudiantIdOuNull,
            boolean uniquementPubliees) {
        Criteria c = dans(institutionId).and("evaluation_id").is(evaluationId);
        if (etudiantIdOuNull != null) {
            c = c.and("etudiant_id").is(etudiantIdOuNull);
        }
        if (uniquementPubliees) {
            c = c.and("statut").in(List.of(Note.StatutNote.PUBLIEE.name(), Note.StatutNote.CORRIGEE.name()));
        }
        return c;
    }

    private QuestionQuiz versQuestionDomaine(QuizQuestionEntity e) {
        return new QuestionQuiz(
                e.id(), e.institutionId(), e.evaluationId(), e.ordre(), e.enonce(),
                json.readValue(e.optionsJson(), LISTE_STRINGS),
                json.readValue(e.reponsesCorrectesJson(), SET_ENTIERS),
                e.points());
    }

    private static EvaluationEntity versEntite(Evaluation e) {
        return new EvaluationEntity(e.id(), e.institutionId(), e.programmeVersionId(), e.semestreId(),
                e.ueId(), e.matiereId(), e.reglementId(), e.reglementVersion(), e.titre(), e.type().name(),
                e.bareme(), e.coefficient(), e.dateEvaluation(), e.evaluationOrigineId(), e.nombreMaximalTentatives(),
                e.dateOuverture(), e.dateLimite(), e.statut().name(), e.createurId(), e.creeLe());
    }

    private static Evaluation versDomaine(EvaluationEntity e) {
        return new Evaluation(e.id(), e.institutionId(), e.programmeVersionId(), e.semestreId(),
                e.ueId(), e.matiereId(), e.reglementId(), e.reglementVersion(), e.titre(),
                Evaluation.TypeEvaluation.valueOf(e.type()), e.bareme(), e.coefficient(), e.dateEvaluation(),
                e.evaluationOrigineId(), e.nombreMaximalTentatives(), e.dateOuverture(), e.dateLimite(),
                Evaluation.StatutEvaluation.valueOf(e.statut()), e.createurId(), e.creeLe());
    }

    private static NoteEntity versEntite(Note n) {
        return new NoteEntity(n.id(), n.institutionId(), n.evaluationId(), n.etudiantId(), n.valeurBrute(),
                n.statutPresence().name(), n.statut().name(), n.versionCourante(), n.motifDerniereCorrection(),
                n.auteurId(), n.creeLe(), n.publieLe(), n.modifieLe());
    }

    private static Note versDomaine(NoteEntity e) {
        return new Note(e.id(), e.institutionId(), e.evaluationId(), e.etudiantId(), e.valeurBrute(),
                Note.StatutPresence.valueOf(e.statutPresence()), Note.StatutNote.valueOf(e.statut()),
                e.versionCourante(), e.motifDerniereCorrection(), e.auteurId(),
                e.creeLe(), e.publieLe(), e.modifieLe());
    }

    private static Note.NoteVersion versVersionDomaine(NoteVersionEntity e) {
        return new Note.NoteVersion(e.id(), e.institutionId(), e.noteId(), e.version(), e.versionPrecedenteId(),
                e.valeurBrute(), Note.StatutPresence.valueOf(e.statutPresence()),
                e.motifCorrection(), e.auteurId(), e.creeLe());
    }
}
