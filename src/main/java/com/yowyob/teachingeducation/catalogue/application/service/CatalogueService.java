package com.yowyob.teachingeducation.catalogue.application.service;

import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterCatalogueUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.out.CoursRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.FichiersPort;
import com.yowyob.teachingeducation.catalogue.domain.CategorieUtilisee;
import com.yowyob.teachingeducation.catalogue.domain.Contenu;
import com.yowyob.teachingeducation.catalogue.domain.RechercheCatalogue;
import com.yowyob.teachingeducation.catalogue.domain.ResumeCours;
import com.yowyob.teachingeducation.catalogue.domain.Unite;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.Optional;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Lecture publique du catalogue : aucun contexte d'utilisateur, aucune institution. La seule
 * barrière est ICI : on ne renvoie que ce qui est public ET publié.
 */
@Service
public class CatalogueService implements ConsulterCatalogueUseCase {

    private final CoursRepositoryPort depot;
    private final FichiersPort fichiers;

    public CatalogueService(CoursRepositoryPort depot, FichiersPort fichiers) {
        this.depot = depot;
        this.fichiers = fichiers;
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<PageReponse<ResumeCours>> publiees(RechercheCatalogue criteres, PageDemandee page) {
        RechercheCatalogue c = criteres == null ? RechercheCatalogue.toutes() : criteres;
        return PageReponse.de(depot.publicsPublies(c, page), depot.compterPublicsPublies(c), page);
    }

    @Override
    @Transactional(readOnly = true)
    public Flux<CategorieUtilisee> categories() {
        return depot.categoriesPubliques();
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<FichePublique> fiche(UUID coursId) {
        return depot.trouverCours(coursId)
                .filter(cours -> cours.diffusion().estPublic())
                .flatMap(cours -> depot.versionPubliee(coursId).flatMap(version -> depot.badges(coursId, version.numero())
                        .map(badges -> new FichePublique(cours, version, badges))))
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Formation introuvable.")));
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<Disponibilite> disponibilite(UUID coursId, UUID uniteId, Integer versionOffre) {
        return depot.unite(uniteId)
                .filter(u -> u.coursId().equals(coursId) && u.institutionId() == null)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Unité introuvable.")))
                .flatMap(u -> depot.versionPubliee(coursId).map(java.util.Optional::of)
                        .defaultIfEmpty(java.util.Optional.empty())
                        .map(enLigne -> {
                            Integer numero = enLigne.map(VersionCours::numero).orElse(null);
                            StatutUnite statut = enLigne.isEmpty() ? StatutUnite.RETIREE
                                    : enLigne.get().unite(uniteId).isPresent() ? StatutUnite.DISPONIBLE
                                    : StatutUnite.SUPPRIMEE;
                            boolean aJour = versionOffre == null || versionOffre.equals(numero);
                            return new Disponibilite(coursId, uniteId, statut, numero, aJour);
                        }));
    }

    /**
     * Sans transaction : la signature du lien par le Kernel est un appel réseau, et une transaction
     * ouverte pendant cet appel retiendrait une connexion à la base par visiteur.
     */
    @Override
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
                    : fichiers.lienPublic(contenu.fichierId()).map(Optional::of).defaultIfEmpty(Optional.<String>empty());
            return lien.map(l -> new ApercuUnite(u.id(), u.titre(), u.type(), contenu.texte(), contenu.url(),
                    l.orElse(null)));
        });
    }
}
