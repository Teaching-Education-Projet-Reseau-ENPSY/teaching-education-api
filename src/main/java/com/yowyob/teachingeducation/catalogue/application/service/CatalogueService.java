package com.yowyob.teachingeducation.catalogue.application.service;

import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterCatalogueUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.out.CoursRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.LienLecturePort;
import com.yowyob.teachingeducation.catalogue.domain.Contenu;
import com.yowyob.teachingeducation.catalogue.domain.ResumeCours;
import com.yowyob.teachingeducation.catalogue.domain.Unite;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

/**
 * Lecture publique du catalogue : aucun contexte d'utilisateur, aucune institution. La seule
 * barrière est ICI : on ne renvoie que ce qui est public ET publié.
 */
@Service
public class CatalogueService implements ConsulterCatalogueUseCase {

    private final CoursRepositoryPort depot;
    private final LienLecturePort liens;

    public CatalogueService(CoursRepositoryPort depot, LienLecturePort liens) {
        this.depot = depot;
        this.liens = liens;
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<PageReponse<ResumeCours>> publiees(PageDemandee page) {
        return PageReponse.de(depot.publicsPublies(page), depot.compterPublicsPublies(), page);
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<FichePublique> fiche(UUID coursId) {
        return depot.trouverCours(coursId)
                .filter(cours -> cours.diffusion().estPublic())
                .flatMap(cours -> depot.versionPubliee(coursId).map(version -> new FichePublique(cours, version)))
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Formation introuvable.")));
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<ApercuUnite> apercu(UUID coursId, UUID uniteId) {
        return fiche(coursId).flatMap(fiche -> {
            Optional<Unite> unite = fiche.version().unite(uniteId).filter(Unite::apercu)
                    .filter(u -> u.contenu() != null);
            if (unite.isEmpty()) {
                return Mono.error(new Erreurs.RessourceIntrouvable("Aperçu introuvable."));
            }
            Unite u = unite.get();
            Contenu contenu = u.contenu();
            Mono<Optional<String>> lien = contenu.fichierId() == null
                    ? Mono.just(Optional.<String>empty())
                    : liens.lienSigne(contenu.fichierId()).map(Optional::of).defaultIfEmpty(Optional.<String>empty());
            return lien.map(l -> new ApercuUnite(u.id(), u.titre(), u.type(), contenu.texte(), contenu.url(),
                    l.orElse(null)));
        });
    }
}
