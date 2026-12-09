package com.yowyob.teachingeducation.evaluation.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.evaluation.application.port.out.StructureAcademiquePort;
import com.yowyob.teachingeducation.evaluation.domain.StructureSemestre;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
class StructureAcademiqueRepositoryAdapter implements StructureAcademiquePort {

    private final R2dbcEntityTemplate template;

    StructureAcademiqueRepositoryAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    private static Criteria dans(UUID institutionId) {
        return where("institution_id").is(institutionId);
    }

    @Override
    public Mono<StructureSemestre> enregistrer(StructureSemestre s) {
        Instant maintenant = Instant.now();
        Criteria critereSem = dans(s.institutionId()).and("semestre_id").is(s.semestreId());

        return template.delete(query(critereSem), MatiereRefEntity.class)
                .then(template.delete(query(critereSem), UeRefEntity.class))
                .then(template.selectOne(query(critereSem), SemestreRefEntity.class)
                        .flatMap(existant -> template.update(new SemestreRefEntity(
                                existant.id(), s.institutionId(), s.programmeVersionId(), s.semestreId(),
                                s.libelle(), s.cloture(), s.clotureLe(), maintenant)))
                        .switchIfEmpty(Mono.defer(() -> template.insert(new SemestreRefEntity(
                                UUID.randomUUID(), s.institutionId(), s.programmeVersionId(), s.semestreId(),
                                s.libelle(), s.cloture(), s.clotureLe(), maintenant)))))
                .thenMany(insererUesEtMatieres(s))
                .then(Mono.just(s));
    }

    @Override
    public Mono<StructureSemestre> trouverSemestre(UUID programmeVersionId, UUID semestreId, UUID institutionId) {
        return template.selectOne(query(dans(institutionId)
                        .and("programme_version_id").is(programmeVersionId)
                        .and("semestre_id").is(semestreId)), SemestreRefEntity.class)
                .flatMap(this::chargerComplet);
    }

    @Override
    public Mono<StructureSemestre> trouverSemestreParId(UUID semestreId, UUID institutionId) {
        return template.selectOne(query(dans(institutionId).and("semestre_id").is(semestreId)),
                        SemestreRefEntity.class)
                .flatMap(this::chargerComplet);
    }

    private Flux<Void> insererUesEtMatieres(StructureSemestre s) {
        List<UeRefEntity> ues = new ArrayList<>();
        List<MatiereRefEntity> matieres = new ArrayList<>();
        for (int i = 0; i < s.ues().size(); i++) {
            StructureSemestre.UniteEnseignement u = s.ues().get(i);
            ues.add(new UeRefEntity(UUID.randomUUID(), s.institutionId(), s.programmeVersionId(),
                    s.semestreId(), u.ueId(), u.code(), u.libelle(), u.credits(), i));
            for (int j = 0; j < u.matieres().size(); j++) {
                StructureSemestre.MatiereAcademique m = u.matieres().get(j);
                matieres.add(new MatiereRefEntity(UUID.randomUUID(), s.institutionId(), s.semestreId(),
                        u.ueId(), m.matiereId(), m.code(), m.libelle(), m.coefficient(), j));
            }
        }
        return Flux.fromIterable(ues)
                .concatMap(template::insert)
                .thenMany(Flux.fromIterable(matieres).concatMap(template::insert))
                .thenMany(Flux.empty());
    }

    private Mono<StructureSemestre> chargerComplet(SemestreRefEntity sem) {
        Criteria critere = dans(sem.institutionId()).and("semestre_id").is(sem.semestreId());
        Mono<List<UeRefEntity>> uesMono = template.select(UeRefEntity.class)
                .matching(query(critere).sort(Sort.by(Sort.Order.asc("ordre"))))
                .all().collectList();
        Mono<List<MatiereRefEntity>> matieresMono = template.select(MatiereRefEntity.class)
                .matching(query(critere).sort(Sort.by(Sort.Order.asc("ordre"))))
                .all().collectList();

        return Mono.zip(uesMono, matieresMono).map(tuple -> {
            Map<UUID, List<StructureSemestre.MatiereAcademique>> parUe = tuple.getT2().stream()
                    .collect(Collectors.groupingBy(
                            MatiereRefEntity::ueId,
                            Collectors.mapping(m -> new StructureSemestre.MatiereAcademique(
                                    m.matiereId(), m.code(), m.libelle(), m.coefficient()), Collectors.toList())));
            List<StructureSemestre.UniteEnseignement> ues = tuple.getT1().stream()
                    .map(u -> new StructureSemestre.UniteEnseignement(
                            u.ueId(), u.code(), u.libelle(), u.credits(),
                            parUe.getOrDefault(u.ueId(), List.of())))
                    .toList();
            return new StructureSemestre(sem.institutionId(), sem.programmeVersionId(), sem.semestreId(),
                    sem.libelle(), sem.cloture(), sem.clotureLe(), ues);
        });
    }
}
