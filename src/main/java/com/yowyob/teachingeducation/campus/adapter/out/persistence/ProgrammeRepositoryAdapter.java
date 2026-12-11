package com.yowyob.teachingeducation.campus.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.campus.application.port.out.ProgrammeRepositoryPort;
import com.yowyob.teachingeducation.campus.domain.EtatProgramme;
import com.yowyob.teachingeducation.campus.domain.Matiere;
import com.yowyob.teachingeducation.campus.domain.Programme;
import com.yowyob.teachingeducation.campus.domain.UniteEnseignement;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
class ProgrammeRepositoryAdapter implements ProgrammeRepositoryPort {

    private final R2dbcEntityTemplate template;

    ProgrammeRepositoryAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    private static Criteria dans(UUID institutionId) {
        return where("institution_id").is(institutionId);
    }

    @Override
    public Mono<Programme> enregistrer(Programme programme) {
        return template.insert(versEntite(programme)).map(ProgrammeRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Programme> mettreAJour(Programme programme) {
        return template.update(versEntite(programme)).map(ProgrammeRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Programme> trouver(UUID programmeId, UUID institutionId) {
        return template.selectOne(query(dans(institutionId).and("id").is(programmeId)), ProgrammeEntity.class)
                .map(ProgrammeRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Boolean> existeVersion(UUID institutionId, UUID programmeOrigineId, int version) {
        return template.exists(
                query(dans(institutionId)
                        .and("programme_origine_id").is(programmeOrigineId)
                        .and("version").is(version)),
                ProgrammeEntity.class);
    }

    @Override
    public Flux<Programme> page(UUID institutionId, PageDemandee page) {
        return template.select(ProgrammeEntity.class)
                .matching(query(dans(institutionId))
                        .sort(Sort.by(Sort.Order.desc("cree_le"), Sort.Order.asc("id")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(ProgrammeRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compter(UUID institutionId) {
        return template.count(query(dans(institutionId)), ProgrammeEntity.class);
    }

    @Override
    public Flux<Programme> pageParEtat(UUID institutionId, EtatProgramme etat, PageDemandee page) {
        return template.select(ProgrammeEntity.class)
                .matching(query(dans(institutionId).and("etat").is(etat.name()))
                        .sort(Sort.by(Sort.Order.desc("cree_le"), Sort.Order.asc("id")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(ProgrammeRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compterParEtat(UUID institutionId, EtatProgramme etat) {
        return template.count(query(dans(institutionId).and("etat").is(etat.name())), ProgrammeEntity.class);
    }

    @Override
    public Mono<UniteEnseignement> enregistrerUe(UniteEnseignement ue) {
        return template.insert(versEntite(ue)).map(ProgrammeRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<UniteEnseignement> trouverUe(UUID ueId, UUID institutionId) {
        return template.selectOne(query(dans(institutionId).and("id").is(ueId)), UniteEnseignementEntity.class)
                .map(ProgrammeRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<UniteEnseignement> listerUes(UUID programmeId, UUID institutionId) {
        return template.select(UniteEnseignementEntity.class)
                .matching(query(dans(institutionId).and("programme_id").is(programmeId))
                        .sort(Sort.by(Sort.Order.asc("code"), Sort.Order.asc("id"))))
                .all()
                .map(ProgrammeRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Matiere> enregistrerMatiere(Matiere matiere) {
        return template.insert(versEntite(matiere)).map(ProgrammeRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Matiere> trouverMatiere(UUID matiereId, UUID institutionId) {
        return template.selectOne(query(dans(institutionId).and("id").is(matiereId)), MatiereEntity.class)
                .map(ProgrammeRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<Matiere> listerMatieres(UUID ueId, UUID institutionId) {
        return template.select(MatiereEntity.class)
                .matching(query(dans(institutionId).and("ue_id").is(ueId))
                        .sort(Sort.by(Sort.Order.asc("intitule"), Sort.Order.asc("id"))))
                .all()
                .map(ProgrammeRepositoryAdapter::versDomaine);
    }

    private static ProgrammeEntity versEntite(Programme p) {
        return new ProgrammeEntity(
                p.id(), p.institutionId(), p.programmeOrigineId(), p.intitule(), p.annee(), p.version(), p.etat().name(), p.creeLe());
    }

    private static Programme versDomaine(ProgrammeEntity e) {
        return new Programme(
                e.id(), e.institutionId(), e.programmeOrigineId(), e.intitule(), e.annee(), e.version(), EtatProgramme.valueOf(e.etat()), e.creeLe());
    }

    private static UniteEnseignementEntity versEntite(UniteEnseignement ue) {
        return new UniteEnseignementEntity(ue.id(), ue.institutionId(), ue.programmeId(), ue.code(), ue.intitule(), ue.credits(), ue.creeLe());
    }

    private static UniteEnseignement versDomaine(UniteEnseignementEntity e) {
        return new UniteEnseignement(e.id(), e.institutionId(), e.programmeId(), e.code(), e.intitule(), e.credits(), e.creeLe());
    }

    private static MatiereEntity versEntite(Matiere m) {
        return new MatiereEntity(m.id(), m.institutionId(), m.ueId(), m.formateurId(), m.intitule(), m.coefficient(), m.creeLe());
    }

    private static Matiere versDomaine(MatiereEntity e) {
        return new Matiere(e.id(), e.institutionId(), e.ueId(), e.formateurId(), e.intitule(), e.coefficient(), e.creeLe());
    }
}