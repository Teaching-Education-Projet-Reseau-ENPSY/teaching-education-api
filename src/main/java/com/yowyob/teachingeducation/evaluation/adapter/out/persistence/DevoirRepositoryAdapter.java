package com.yowyob.teachingeducation.evaluation.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.evaluation.application.port.out.DevoirRepositoryPort;
import com.yowyob.teachingeducation.evaluation.domain.DepotDevoir;
import com.yowyob.teachingeducation.evaluation.domain.Devoir;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.data.relational.core.query.Update;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
class DevoirRepositoryAdapter implements DevoirRepositoryPort {

    private final R2dbcEntityTemplate template;

    DevoirRepositoryAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    private static Criteria dans(UUID institutionId) {
        return where("institution_id").is(institutionId);
    }

    @Override
    public Mono<Devoir> creerDevoir(Devoir devoir) {
        return template.insert(versEntite(devoir)).map(DevoirRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Devoir> mettreAJourDevoir(Devoir devoir) {
        return template.update(versEntite(devoir)).map(DevoirRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Void> archiverVersionDevoir(Devoir.VersionDevoir v) {
        return template.insert(new DevoirVersionEntity(v.id(), v.institutionId(), v.devoirId(), v.version(),
                v.titre(), v.consignes(), v.dateLimite(), v.modifiePar(), v.modifieLe())).then();
    }

    @Override
    public Mono<Devoir> trouverDevoir(UUID devoirId, UUID institutionId) {
        return template.selectOne(query(dans(institutionId).and("id").is(devoirId)), DevoirEntity.class)
                .map(DevoirRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<Devoir> listerDevoirs(UUID institutionId, UUID matiereId, boolean uniquementVisiblesEtudiants,
            PageDemandee page) {
        return template.select(DevoirEntity.class)
                .matching(query(critereDevoirs(institutionId, matiereId, uniquementVisiblesEtudiants))
                        .sort(Sort.by(Sort.Order.desc("cree_le"), Sort.Order.asc("id")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(DevoirRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compterDevoirs(UUID institutionId, UUID matiereId, boolean uniquementVisiblesEtudiants) {
        return template.count(query(critereDevoirs(institutionId, matiereId, uniquementVisiblesEtudiants)),
                DevoirEntity.class);
    }

    @Override
    public Mono<DepotDevoir> creerDepot(DepotDevoir depot) {
        return template.insert(versEntite(depot)).map(DevoirRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<DepotDevoir> mettreAJourDepot(DepotDevoir depot) {
        return template.update(versEntite(depot)).map(DevoirRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<DepotDevoir> trouverDepot(UUID depotId, UUID devoirId, UUID institutionId) {
        return template.selectOne(query(dans(institutionId).and("id").is(depotId).and("devoir_id").is(devoirId)),
                        DepotEntity.class)
                .map(DevoirRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<DepotDevoir> listerDepots(UUID devoirId, UUID institutionId, String etudiantIdOuNull,
            PageDemandee page) {
        return template.select(DepotEntity.class)
                .matching(query(critereDepots(devoirId, institutionId, etudiantIdOuNull))
                        .sort(Sort.by(Sort.Order.desc("depose_le"), Sort.Order.asc("id")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(DevoirRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compterDepots(UUID devoirId, UUID institutionId, String etudiantIdOuNull) {
        return template.count(query(critereDepots(devoirId, institutionId, etudiantIdOuNull)), DepotEntity.class);
    }

    @Override
    public Mono<Integer> compterTentativesEtudiant(UUID devoirId, String etudiantId, UUID institutionId) {
        return template.count(query(dans(institutionId).and("devoir_id").is(devoirId).and("etudiant_id").is(etudiantId)),
                        DepotEntity.class)
                .map(Long::intValue);
    }

    @Override
    public Mono<Void> marquerDepotsPrecedentsRemplaces(UUID devoirId, String etudiantId, UUID institutionId) {
        return template.update(
                query(dans(institutionId).and("devoir_id").is(devoirId).and("etudiant_id").is(etudiantId)
                        .and("est_courant").is(true)),
                Update.update("est_courant", false),
                DepotEntity.class).then();
    }

    private static Criteria critereDevoirs(UUID institutionId, UUID matiereId, boolean uniquementVisiblesEtudiants) {
        Criteria c = dans(institutionId);
        if (matiereId != null) {
            c = c.and("matiere_id").is(matiereId);
        }
        if (uniquementVisiblesEtudiants) {
            c = c.and("statut").in(List.of(Devoir.StatutDevoir.PUBLIE.name(), Devoir.StatutDevoir.FERME.name()));
        }
        return c;
    }

    private static Criteria critereDepots(UUID devoirId, UUID institutionId, String etudiantIdOuNull) {
        Criteria c = dans(institutionId).and("devoir_id").is(devoirId);
        if (etudiantIdOuNull != null) {
            c = c.and("etudiant_id").is(etudiantIdOuNull);
        }
        return c;
    }

    private static DevoirEntity versEntite(Devoir d) {
        return new DevoirEntity(d.id(), d.institutionId(), d.matiereId(), d.titre(), d.consignes(), d.dateLimite(),
                d.tailleMaxOctets(), d.typesAutorises(), d.statut().name(), d.version(), d.createurId(),
                d.creeLe(), d.modifieLe(), d.publieLe(), d.fermeLe());
    }

    private static Devoir versDomaine(DevoirEntity e) {
        return new Devoir(e.id(), e.institutionId(), e.matiereId(), e.titre(), e.consignes(), e.dateLimite(),
                e.tailleMaxOctets(), e.typesAutorises(), Devoir.StatutDevoir.valueOf(e.statut()), e.version(),
                e.createurId(), e.creeLe(), e.modifieLe(), e.publieLe(), e.fermeLe());
    }

    private static DepotEntity versEntite(DepotDevoir d) {
        return new DepotEntity(d.id(), d.institutionId(), d.devoirId(), d.etudiantId(), d.numeroTentative(),
                d.estCourant(), d.estEnRetard(), d.accuseReception(), d.contenuTexte(), d.fichierId(),
                d.nomFichier(), d.typeFichier(), d.tailleOctets(), d.deposeLe(), d.commentaireCorrection(),
                d.corrigePar(), d.corrigeLe());
    }

    private static DepotDevoir versDomaine(DepotEntity e) {
        return new DepotDevoir(e.id(), e.institutionId(), e.devoirId(), e.etudiantId(), e.numeroTentative(),
                e.estCourant(), e.estEnRetard(), e.accuseReception(), e.contenuTexte(), e.fichierId(),
                e.nomFichier(), e.typeFichier(), e.tailleOctets(), e.deposeLe(), e.commentaireCorrection(),
                e.corrigePar(), e.corrigeLe());
    }
}
