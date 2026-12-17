package com.yowyob.teachingeducation.plateforme.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.plateforme.application.port.out.FichierRepositoryPort;
import com.yowyob.teachingeducation.plateforme.domain.Fichier;
import com.yowyob.teachingeducation.plateforme.domain.UsageFichier;
import com.yowyob.teachingeducation.shared.web.Erreurs;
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
class FichierRepositoryAdapter implements FichierRepositoryPort {

    private final R2dbcEntityTemplate template;

    FichierRepositoryAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    @Override
    public Mono<Fichier> enregistrer(Fichier fichier) {
        return template.insert(versEntite(fichier)).map(FichierRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Fichier> rattacherInstitution(Fichier fichier) {
        return template.update(FichierEntity.class)
                .matching(query(where("id").is(fichier.id()).and("institution_id").isNull()))
                .apply(Update.update("institution_id", fichier.institutionId()))
                .flatMap(nombre -> nombre == 0
                        ? Mono.error(new Erreurs.Conflit(
                                "FICHIER_DEJA_RATTACHE", "Ce fichier est déjà rattaché à une institution."))
                        : Mono.just(fichier));
    }

    @Override
    public Mono<Fichier> trouver(UUID fichierId, UUID institutionId) {
        return template.selectOne(query(where("institution_id").is(institutionId).and("id").is(fichierId)),
                FichierEntity.class).map(FichierRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Fichier> trouverPublic(UUID fichierId) {
        return template.selectOne(query(where("id").is(fichierId).and("institution_id").isNull()), FichierEntity.class)
                .map(FichierRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Fichier> trouverParKernelFileId(String kernelFileId) {
        return template.selectOne(query(where("kernel_file_id").is(kernelFileId)), FichierEntity.class)
                .map(FichierRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<Fichier> page(UUID institutionId, String proprietaireId, PageDemandee page) {
        Criteria filtre = where("institution_id").is(institutionId);
        if (proprietaireId != null) {
            filtre = filtre.and("proprietaire_id").is(proprietaireId);
        }
        return template.select(FichierEntity.class)
                .matching(query(filtre)
                        .sort(Sort.by(Sort.Order.desc("cree_le"), Sort.Order.asc("id")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(FichierRepositoryAdapter::versDomaine);
    }

    @Override
    public Flux<Fichier> pagePublics(String proprietaireId, PageDemandee page) {
        Criteria filtre = where("institution_id").isNull().and("proprietaire_id").is(proprietaireId);
        return template.select(FichierEntity.class)
                .matching(query(filtre)
                        .sort(Sort.by(Sort.Order.desc("cree_le"), Sort.Order.asc("id")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(FichierRepositoryAdapter::versDomaine);
    }

    @Override
    public Mono<Long> compter(UUID institutionId, String proprietaireId) {
        Criteria filtre = where("institution_id").is(institutionId);
        if (proprietaireId != null) {
            filtre = filtre.and("proprietaire_id").is(proprietaireId);
        }
        return template.count(query(filtre), FichierEntity.class);
    }

    @Override
    public Mono<Long> compterPublics(String proprietaireId) {
        return template.count(query(where("institution_id").isNull().and("proprietaire_id").is(proprietaireId)),
                FichierEntity.class);
    }

    @Override
    public Mono<Long> compterTous() {
        return template.count(query(Criteria.empty()), FichierEntity.class);
    }

    private static FichierEntity versEntite(Fichier f) {
        return new FichierEntity(f.id(), f.kernelFileId(), f.institutionId(), f.proprietaireId(), f.usage().name(),
                f.nom(), f.typeMime(), f.tailleOctets(), f.creeLe());
    }

    private static Fichier versDomaine(FichierEntity e) {
        return new Fichier(e.id(), e.kernelFileId(), e.institutionId(), e.proprietaireId(),
                UsageFichier.valueOf(e.usage()), e.nom(), e.typeMime(), e.tailleOctets(), e.creeLe());
    }
}
