package com.yowyob.teachingeducation.campus.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.campus.application.port.out.ClasseVirtuelleRepositoryPort;
import com.yowyob.teachingeducation.campus.domain.ClasseMembre;
import com.yowyob.teachingeducation.campus.domain.ClasseVirtuelle;
import com.yowyob.teachingeducation.campus.domain.EtatInscription;
import com.yowyob.teachingeducation.campus.domain.RoleClasse;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
class ClasseVirtuelleRepositoryAdapter implements ClasseVirtuelleRepositoryPort {

    private final R2dbcEntityTemplate template;

    ClasseVirtuelleRepositoryAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    private static Criteria dans(UUID institutionId) {
        return where("institution_id").is(institutionId);
    }

    @Override
    public Mono<ClasseVirtuelle> enregistrer(ClasseVirtuelle classe) {
        return template.insert(versEntite(classe)).map(ClasseVirtuelleRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<ClasseVirtuelle> mettreAJour(ClasseVirtuelle classe) {
        return template.update(versEntite(classe)).map(ClasseVirtuelleRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<ClasseVirtuelle> trouver(UUID classeId, UUID institutionId) {
        return template.selectOne(query(dans(institutionId).and("id").is(classeId)), ClasseVirtuelleEntity.class)
                .map(ClasseVirtuelleRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<ClasseVirtuelle> page(UUID institutionId, PageDemandee page) {
        return template.select(ClasseVirtuelleEntity.class)
                .matching(query(dans(institutionId))
                        .sort(Sort.by(Sort.Order.desc("cree_le"), Sort.Order.asc("id")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(ClasseVirtuelleRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compter(UUID institutionId) {
        return template.count(query(dans(institutionId)), ClasseVirtuelleEntity.class);
    }

    @Override
    public Flux<ClasseVirtuelle> pagePourMembre(UUID institutionId, String utilisateurId, PageDemandee page) {
        return idsClassesDuMembre(institutionId, utilisateurId)
                .flatMapMany(ids -> ids.isEmpty()
                        ? Flux.empty()
                        : template.select(ClasseVirtuelleEntity.class)
                                .matching(query(dans(institutionId).and("id").in(ids))
                                        .sort(Sort.by(Sort.Order.desc("cree_le"), Sort.Order.asc("id")))
                                        .limit(page.taille())
                                        .offset(page.decalage()))
                                .all()
                                .map(ClasseVirtuelleRepositoryAdapter::versDomaine));
    }

    @Override
    public Mono<Long> compterPourMembre(UUID institutionId, String utilisateurId) {
        return idsClassesDuMembre(institutionId, utilisateurId)
                .map(ids -> (long) ids.size());
    }

    @Override
    public Flux<ClasseVirtuelle> pagePourEtudiantActif(UUID institutionId, String etudiantId, PageDemandee page) {
        return critereClassesEtudiantActif(institutionId, etudiantId)
                .flatMapMany(critere -> template.select(ClasseVirtuelleEntity.class)
                        .matching(query(critere)
                                .sort(Sort.by(Sort.Order.desc("cree_le"), Sort.Order.asc("id")))
                                .limit(page.taille())
                                .offset(page.decalage()))
                        .all()
                        .map(ClasseVirtuelleRepositoryAdapter::versDomaine));
    }

    @Override
    public Mono<Long> compterPourEtudiantActif(UUID institutionId, String etudiantId) {
        return critereClassesEtudiantActif(institutionId, etudiantId)
                .flatMap(critere -> template.count(query(critere), ClasseVirtuelleEntity.class))
                .defaultIfEmpty(0L);
    }

    private Mono<Criteria> critereClassesEtudiantActif(UUID institutionId, String etudiantId) {
        return idsClassesDuMembre(institutionId, etudiantId)
                .flatMap(classeIds -> {
                    if (classeIds.isEmpty()) {
                        return Mono.empty();
                    }
                    return template.select(InscriptionEntity.class)
                            .matching(query(dans(institutionId)
                                    .and("etudiant_id").is(etudiantId)
                                    .and("etat").is(EtatInscription.ACTIVE.name())))
                            .all()
                            .map(InscriptionEntity::programmeId)
                            .distinct()
                            .collectList()
                            .map(programmesActifs -> {
                                Criteria filtreProgramme = programmesActifs.isEmpty()
                                        ? where("programme_id").isNull()
                                        : where("programme_id").isNull().or("programme_id").in(programmesActifs);
                                return dans(institutionId)
                                        .and("id").in(classeIds)
                                        .and(filtreProgramme);
                            });
                });
    }

    private Mono<List<UUID>> idsClassesDuMembre(UUID institutionId, String utilisateurId) {
        return template.select(ClasseMembreEntity.class)
                .matching(query(dans(institutionId).and("utilisateur_id").is(utilisateurId)))
                .all()
                .map(ClasseMembreEntity::classeId)
                .distinct()
                .collectList();
    }

    @Override
    public Mono<ClasseMembre> enregistrerMembre(ClasseMembre membre) {
        return template.insert(versEntiteMembre(membre)).map(ClasseVirtuelleRepositoryAdapter::versDomaineMembre);
    }

    @Override
    public Mono<Boolean> existeMembre(UUID institutionId, UUID classeId, String utilisateurId, RoleClasse role) {
        return template.exists(
                query(dans(institutionId)
                        .and("classe_id").is(classeId)
                        .and("utilisateur_id").is(utilisateurId)
                        .and("role").is(role.name())),
                ClasseMembreEntity.class);
    }

    @Override
    public Mono<Boolean> estMembre(UUID institutionId, UUID classeId, String utilisateurId) {
        return template.exists(
                query(dans(institutionId)
                        .and("classe_id").is(classeId)
                        .and("utilisateur_id").is(utilisateurId)),
                ClasseMembreEntity.class);
    }

    @Override
    public Flux<ClasseMembre> listerMembres(UUID classeId, UUID institutionId) {
        return template.select(ClasseMembreEntity.class)
                .matching(query(dans(institutionId).and("classe_id").is(classeId))
                        .sort(Sort.by(Sort.Order.asc("role"), Sort.Order.asc("cree_le"))))
                .all()
                .map(ClasseVirtuelleRepositoryAdapter::versDomaineMembre);
    }

    @Override
    public Mono<Void> retirerMembre(UUID membreId, UUID classeId, UUID institutionId) {
        return template.delete(
                query(dans(institutionId).and("classe_id").is(classeId).and("id").is(membreId)),
                ClasseMembreEntity.class).then();
    }

    @Override
    public Mono<Void> retirerMembreDesClassesDuProgramme(UUID institutionId, UUID programmeId, String utilisateurId) {
        return template.select(ClasseVirtuelleEntity.class)
                .matching(query(dans(institutionId).and("programme_id").is(programmeId)))
                .all()
                .map(ClasseVirtuelleEntity::id)
                .collectList()
                .flatMap(classeIds -> classeIds.isEmpty()
                        ? Mono.empty()
                        : template.delete(
                                query(dans(institutionId)
                                        .and("classe_id").in(classeIds)
                                        .and("utilisateur_id").is(utilisateurId)),
                                ClasseMembreEntity.class).then());
    }

    private static ClasseVirtuelleEntity versEntite(ClasseVirtuelle c) {
        return new ClasseVirtuelleEntity(c.id(), c.institutionId(), c.nom(), c.anneeAcademique(), c.archivee(), c.programmeId(), c.matiereId(), c.creeLe());
    }

    private static ClasseVirtuelle versDomaine(ClasseVirtuelleEntity e) {
        return new ClasseVirtuelle(e.id(), e.institutionId(), e.nom(), e.anneeAcademique(), e.archivee(), e.programmeId(), e.matiereId(), e.creeLe());
    }

    private static ClasseMembreEntity versEntiteMembre(ClasseMembre m) {
        return new ClasseMembreEntity(m.id(), m.institutionId(), m.classeId(), m.utilisateurId(), m.role().name(), m.creeLe());
    }

    private static ClasseMembre versDomaineMembre(ClasseMembreEntity e) {
        return new ClasseMembre(e.id(), e.institutionId(), e.classeId(), e.utilisateurId(), RoleClasse.valueOf(e.role()), e.creeLe());
    }
}