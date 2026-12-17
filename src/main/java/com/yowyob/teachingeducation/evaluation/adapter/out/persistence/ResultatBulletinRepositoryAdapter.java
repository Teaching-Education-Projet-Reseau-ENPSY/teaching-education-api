package com.yowyob.teachingeducation.evaluation.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.evaluation.application.port.out.ResultatBulletinRepositoryPort;
import com.yowyob.teachingeducation.evaluation.domain.Bulletin;
import com.yowyob.teachingeducation.evaluation.domain.CalculateurMoyennes;
import com.yowyob.teachingeducation.evaluation.domain.Evaluation;
import com.yowyob.teachingeducation.evaluation.domain.Note;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.math.BigDecimal;
import java.util.List;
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
class ResultatBulletinRepositoryAdapter implements ResultatBulletinRepositoryPort {

    private static final TypeReference<List<UeSnapshot>> TYPE_UES = new TypeReference<>() {};

    private final R2dbcEntityTemplate template;
    private final ObjectMapper json;

    ResultatBulletinRepositoryAdapter(R2dbcEntityTemplate template, ObjectMapper json) {
        this.template = template;
        this.json = json;
    }

    private static Criteria dans(UUID institutionId) {
        return where("institution_id").is(institutionId);
    }

    @Override
    public Mono<CalculateurMoyennes.ResultatSemestre> enregistrerResultat(CalculateurMoyennes.ResultatSemestre r) {
        List<UeSnapshot> uesSnapshot = r.ues().stream()
                .map(u -> new UeSnapshot(
                        u.ueId(), u.code(), u.libelle(), u.credits(), u.creditsAcquis(),
                        u.moyenne(), u.nonEvaluee(), u.validee(),
                        u.matieres().stream()
                                .map(m -> new MatiereSnapshot(
                                        m.matiereId(), m.code(), m.libelle(), m.coefficient(),
                                        m.moyenne(), m.nonEvaluee(),
                                        m.notes().stream()
                                                .map(n -> new NoteSnapshot(
                                                        n.evaluationId(), n.titre(), n.type().name(), n.coefficient(),
                                                        n.noteId(), n.versionNote(), n.rattrapageEvaluationId(),
                                                        n.rattrapageVersionNote(), n.noteRetenueSur20(),
                                                        n.statutPresence().name(), n.exclue()))
                                                .toList()))
                                .toList()))
                .toList();

        ResultatCalculEntity entite = new ResultatCalculEntity(
                r.calculId(), r.institutionId(), r.etudiantId(), r.programmeVersionId(), r.semestreId(),
                r.reglementId(), r.reglementVersion(), r.seuilValidation(), r.moyenneSemestre(),
                r.nonEvalue(), r.creditsAcquis(), r.creditsTotaux(),
                json.writeValueAsString(uesSnapshot), r.calculeLe());

        return template.insert(entite).thenReturn(r);
    }

    @Override
    public Mono<CalculateurMoyennes.ResultatSemestre> trouverResultat(UUID calculId, UUID institutionId) {
        return template.selectOne(query(dans(institutionId).and("id").is(calculId)), ResultatCalculEntity.class)
                .map(this::versDomaine);
    }

    @Override
    public Mono<CalculateurMoyennes.ResultatSemestre> trouverDernierResultat(
            UUID institutionId, String etudiantId, UUID programmeVersionId, UUID semestreId) {
        return template.select(ResultatCalculEntity.class)
                .matching(query(dans(institutionId)
                        .and("etudiant_id").is(etudiantId)
                        .and("programme_version_id").is(programmeVersionId)
                        .and("semestre_id").is(semestreId))
                        .sort(Sort.by(Sort.Order.desc("calcule_le")))
                        .limit(1))
                .first()
                .map(this::versDomaine);
    }

    @Override
    public Flux<CalculateurMoyennes.ResultatSemestre> listerDerniersResultatsSemestre(
            UUID institutionId, UUID programmeVersionId, UUID semestreId) {
        return template.select(ResultatCalculEntity.class)
                .matching(query(dans(institutionId)
                        .and("programme_version_id").is(programmeVersionId)
                        .and("semestre_id").is(semestreId))
                        .sort(Sort.by(Sort.Order.desc("calcule_le"))))
                .all()
                .distinct(ResultatCalculEntity::etudiantId)
                .map(this::versDomaine);
    }

    @Override
    public Mono<Bulletin> creerBulletin(Bulletin b) {
        return template.insert(versEntite(b)).map(ResultatBulletinRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Bulletin> mettreAJourBulletin(Bulletin b) {
        return template.update(versEntite(b)).map(ResultatBulletinRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Bulletin> trouverBulletin(UUID bulletinId, UUID institutionId) {
        return template.selectOne(query(dans(institutionId).and("id").is(bulletinId)), BulletinEntity.class)
                .map(ResultatBulletinRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Bulletin> trouverBulletinActif(UUID institutionId, String etudiantId, UUID semestreId) {
        return template.select(BulletinEntity.class)
                .matching(query(dans(institutionId)
                        .and("etudiant_id").is(etudiantId)
                        .and("semestre_id").is(semestreId)
                        .and("statut").is(Bulletin.StatutBulletin.ACTIF.name()))
                        .sort(Sort.by(Sort.Order.desc("version")))
                        .limit(1))
                .first()
                .map(ResultatBulletinRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<Bulletin> listerBulletins(UUID institutionId, String etudiantIdOuNull, PageDemandee page) {
        return template.select(BulletinEntity.class)
                .matching(query(critereBulletins(institutionId, etudiantIdOuNull))
                        .sort(Sort.by(Sort.Order.desc("genere_le"), Sort.Order.desc("version")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(ResultatBulletinRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compterBulletins(UUID institutionId, String etudiantIdOuNull) {
        return template.count(query(critereBulletins(institutionId, etudiantIdOuNull)), BulletinEntity.class);
    }

    private static Criteria critereBulletins(UUID institutionId, String etudiantIdOuNull) {
        Criteria c = dans(institutionId);
        if (etudiantIdOuNull != null && !etudiantIdOuNull.isBlank()) {
            c = c.and("etudiant_id").is(etudiantIdOuNull);
        }
        return c;
    }

    private CalculateurMoyennes.ResultatSemestre versDomaine(ResultatCalculEntity e) {
        List<UeSnapshot> uesSnapshot = json.readValue(e.snapshotJson(), TYPE_UES);
        List<CalculateurMoyennes.ResultatUe> ues = uesSnapshot.stream()
                .map(u -> new CalculateurMoyennes.ResultatUe(
                        u.ueId(), u.code(), u.libelle(), u.credits(), u.creditsAcquis(),
                        u.moyenne(), null, u.nonEvaluee(), u.validee(),
                        u.matieres().stream()
                                .map(m -> new CalculateurMoyennes.ResultatMatiere(
                                        m.matiereId(), m.code(), m.libelle(), m.coefficient(),
                                        m.moyenne(), null, m.nonEvaluee(),
                                        m.notes().stream()
                                                .map(n -> new CalculateurMoyennes.DetailNoteEvaluation(
                                                        n.evaluationId(), n.titre(),
                                                        Evaluation.TypeEvaluation.valueOf(n.type()),
                                                        n.coefficient(), n.noteId(), n.versionNote(),
                                                        n.rattrapageEvaluationId(), n.rattrapageVersionNote(),
                                                        n.noteRetenueSur20(),
                                                        Note.StatutPresence.valueOf(n.statutPresence()),
                                                        n.exclue()))
                                                .toList()))
                                .toList()))
                .toList();
        return new CalculateurMoyennes.ResultatSemestre(
                e.id(), e.institutionId(), e.etudiantId(), e.programmeVersionId(), e.semestreId(),
                e.reglementId(), e.reglementVersion(), e.seuilValidation(), e.moyenneSemestre(),
                e.nonEvalue(), e.creditsAcquis(), e.creditsTotaux(), e.calculeLe(), ues);
    }

    private static BulletinEntity versEntite(Bulletin b) {
        return new BulletinEntity(b.id(), b.institutionId(), b.etudiantId(), b.programmeVersionId(),
                b.semestreId(), b.version(), b.statut().name(), b.remplaceParId(), b.calculId(),
                b.fichierId(), b.empreinteSha256(), b.generePar(), b.genereLe());
    }

    private static Bulletin versDomaine(BulletinEntity e) {
        return new Bulletin(e.id(), e.institutionId(), e.etudiantId(), e.programmeVersionId(),
                e.semestreId(), e.version(), Bulletin.StatutBulletin.valueOf(e.statut()),
                e.remplaceParId(), e.calculId(), e.fichierId(), e.empreinteSha256(),
                e.generePar(), e.genereLe());
    }

    private record UeSnapshot(
            UUID ueId, String code, String libelle, int credits, int creditsAcquis,
            BigDecimal moyenne, boolean nonEvaluee, boolean validee, List<MatiereSnapshot> matieres) {
    }

    private record MatiereSnapshot(
            UUID matiereId, String code, String libelle, BigDecimal coefficient,
            BigDecimal moyenne, boolean nonEvaluee, List<NoteSnapshot> notes) {
    }

    private record NoteSnapshot(
            UUID evaluationId, String titre, String type, BigDecimal coefficient,
            UUID noteId, int versionNote, UUID rattrapageEvaluationId, Integer rattrapageVersionNote,
            BigDecimal noteRetenueSur20, String statutPresence, boolean exclue) {
    }
}
