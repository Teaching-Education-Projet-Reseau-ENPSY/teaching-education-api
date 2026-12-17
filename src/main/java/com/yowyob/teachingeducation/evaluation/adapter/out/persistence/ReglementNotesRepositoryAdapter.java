package com.yowyob.teachingeducation.evaluation.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.evaluation.application.port.out.ReglementNotesRepositoryPort;
import com.yowyob.teachingeducation.evaluation.domain.ReglementNotes;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
class ReglementNotesRepositoryAdapter implements ReglementNotesRepositoryPort {

    private final R2dbcEntityTemplate template;

    ReglementNotesRepositoryAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    private static Criteria dans(UUID institutionId) {
        return where("institution_id").is(institutionId);
    }

    @Override
    public Mono<ReglementNotes> enregistrer(ReglementNotes r) {
        return template.insert(versEntite(r)).map(ReglementNotesRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<ReglementNotes> trouver(UUID reglementId, UUID institutionId) {
        return template.selectOne(query(dans(institutionId).and("id").is(reglementId)), ReglementNotesEntity.class)
                .map(ReglementNotesRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<ReglementNotes> trouverDernier(UUID programmeVersionId, UUID institutionId) {
        return template.select(ReglementNotesEntity.class)
                .matching(query(dans(institutionId).and("programme_version_id").is(programmeVersionId))
                        .sort(Sort.by(Sort.Order.desc("version")))
                        .limit(1))
                .first()
                .map(ReglementNotesRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<ReglementNotes> listerParProgramme(UUID programmeVersionId, UUID institutionId, PageDemandee page) {
        return template.select(ReglementNotesEntity.class)
                .matching(query(dans(institutionId).and("programme_version_id").is(programmeVersionId))
                        .sort(Sort.by(Sort.Order.desc("version")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(ReglementNotesRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compterParProgramme(UUID programmeVersionId, UUID institutionId) {
        return template.count(query(dans(institutionId).and("programme_version_id").is(programmeVersionId)),
                ReglementNotesEntity.class);
    }

    private static ReglementNotesEntity versEntite(ReglementNotes r) {
        return new ReglementNotesEntity(r.id(), r.institutionId(), r.programmeVersionId(), r.version(),
                r.seuilValidation(), r.compensationAutorisee(), r.regleRattrapage().name(),
                r.absenceNonJustifieeVautZero(), r.creePar(), r.creeLe());
    }

    private static ReglementNotes versDomaine(ReglementNotesEntity e) {
        return new ReglementNotes(e.id(), e.institutionId(), e.programmeVersionId(), e.version(),
                e.seuilValidation(), e.compensationAutorisee(),
                ReglementNotes.RegleRattrapage.valueOf(e.regleRattrapage()),
                e.absenceNonJustifieeVautZero(), e.creePar(), e.creeLe());
    }
}
