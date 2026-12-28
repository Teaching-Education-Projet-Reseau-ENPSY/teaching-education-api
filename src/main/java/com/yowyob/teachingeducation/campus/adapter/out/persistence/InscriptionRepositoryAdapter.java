package com.yowyob.teachingeducation.campus.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.campus.application.port.out.InscriptionRepositoryPort;
import com.yowyob.teachingeducation.campus.domain.EtatInscription;
import com.yowyob.teachingeducation.campus.domain.Inscription;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.data.relational.core.query.Update;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
class InscriptionRepositoryAdapter implements InscriptionRepositoryPort {

    private final R2dbcEntityTemplate template;

    InscriptionRepositoryAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    private static Criteria dans(UUID institutionId) {
        return where("institution_id").is(institutionId);
    }

    @Override
    public Mono<Inscription> enregistrer(Inscription inscription) {
        return template.insert(versEntite(inscription)).map(InscriptionRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Inscription> mettreAJour(Inscription inscription) {
        return template.update(versEntite(inscription)).map(InscriptionRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Boolean> mettreAJourSiEtat(Inscription inscription, EtatInscription etatAttendu) {
        return template.update(
                        query(dans(inscription.institutionId())
                                .and("id").is(inscription.id())
                                .and("etat").is(etatAttendu.name())),
                        Update.update("etat", inscription.etat().name()),
                        InscriptionEntity.class)
                .map(nb -> nb > 0);
    }

    @Override
    public Mono<Inscription> trouver(UUID inscriptionId, UUID institutionId) {
        return template.selectOne(query(dans(institutionId).and("id").is(inscriptionId)), InscriptionEntity.class)
                .map(InscriptionRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Inscription> trouverParEtudiantEtProgramme(UUID institutionId, String etudiantId, UUID programmeId) {
        String idNormalise = etudiantId == null ? "" : etudiantId.trim();
        return template.selectOne(
                query(dans(institutionId)
                        .and("etudiant_id").is(idNormalise)
                        .and("programme_id").is(programmeId)
                        .and("etat").not(EtatInscription.ANNULEE.name())),
                InscriptionEntity.class)
                .map(InscriptionRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Boolean> existeInscription(UUID institutionId, String etudiantId, UUID programmeId) {
        String idNormalise = etudiantId == null ? "" : etudiantId.trim();
        return template.exists(
                query(dans(institutionId)
                        .and("etudiant_id").is(idNormalise)
                        .and("programme_id").is(programmeId)),
                InscriptionEntity.class);
    }

    @Override
    public Mono<Boolean> existeInscriptionActive(UUID institutionId, String etudiantId, UUID programmeId) {
        String idNormalise = etudiantId == null ? "" : etudiantId.trim();
        return template.exists(
                query(dans(institutionId)
                        .and("etudiant_id").is(idNormalise)
                        .and("programme_id").is(programmeId)
                        .and("etat").is(EtatInscription.ACTIVE.name())),
                InscriptionEntity.class);
    }

    @Override
    public Flux<Inscription> pageParProgramme(UUID institutionId, UUID programmeId, PageDemandee page) {
        return template.select(InscriptionEntity.class)
                .matching(query(dans(institutionId).and("programme_id").is(programmeId))
                        .sort(Sort.by(Sort.Order.desc("date_inscription"), Sort.Order.asc("id")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(InscriptionRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compterParProgramme(UUID institutionId, UUID programmeId) {
        return template.count(query(dans(institutionId).and("programme_id").is(programmeId)), InscriptionEntity.class);
    }

    private static InscriptionEntity versEntite(Inscription i) {
        return new InscriptionEntity(
                i.id(), i.institutionId(), i.etudiantId().trim(), i.programmeId(), i.dateInscription(), i.etat().name(), i.creeLe());
    }

    private static Inscription versDomaine(InscriptionEntity e) {
        return new Inscription(
                e.id(), e.institutionId(), e.etudiantId(), e.programmeId(), e.dateInscription(), EtatInscription.valueOf(e.etat()), e.creeLe());
    }
}