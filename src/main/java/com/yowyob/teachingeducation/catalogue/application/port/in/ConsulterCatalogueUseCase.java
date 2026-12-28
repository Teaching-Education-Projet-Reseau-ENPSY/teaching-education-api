package com.yowyob.teachingeducation.catalogue.application.port.in;

import com.yowyob.teachingeducation.catalogue.domain.BadgesCours;
import com.yowyob.teachingeducation.catalogue.domain.CategorieUtilisee;
import com.yowyob.teachingeducation.catalogue.domain.Cours;
import com.yowyob.teachingeducation.catalogue.domain.RechercheCatalogue;
import com.yowyob.teachingeducation.catalogue.domain.ResumeCours;
import com.yowyob.teachingeducation.catalogue.domain.TypeUnite;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Lecture PUBLIQUE d'une formation, sans compte (RF-VTE-01). Seules les formations publiques
 * (gratuites ou payantes) dont une version est publiée sont visibles : un cours privé campus, un
 * brouillon, un cours en revue ou retiré répondent tous « introuvable » (RNF-06).
 */
public interface ConsulterCatalogueUseCase {

    /**
     * Formations publiques publiées qui répondent aux critères (CU26) : recherche plein texte sur le
     * titre et la description, filtres langue et gratuit / payant. Les plus pertinentes d'abord s'il
     * y a des mots-clés, sinon les plus récentes.
     */
    Mono<PageReponse<ResumeCours>> publiees(RechercheCatalogue criteres, PageDemandee page);

    /** Catégories utilisées par les formations publiques publiées, avec leur nombre de formations. */
    Flux<CategorieUtilisee> categories();

    /** Fiche : descriptif et plan (sections, unités). Aucun contenu n'y figure. */
    Mono<FichePublique> fiche(UUID coursId);

    /** Contenu d'une unité marquée « aperçu libre » ; 404 pour toute autre unité. */
    Mono<ApercuUnite> apercu(UUID coursId, UUID uniteId);

    /**
     * Disponibilité d'une unité d'une formation publique (TE-09-11) : dans la version en ligne, retirée
     * avec la formation, ou absente de la version en ligne (supprimée depuis). 404 si l'unité n'a jamais
     * été publiée dans cette formation.
     *
     * @param versionOffre version connue de l'appelant (panier, offre) ; nulle si aucune
     */
    Mono<Disponibilite> disponibilite(UUID coursId, UUID uniteId, Integer versionOffre);

    enum StatutUnite { DISPONIBLE, RETIREE, SUPPRIMEE }

    /**
     * @param versionEnLigne version publiée actuelle, nulle si la formation est retirée
     * @param aJour          la version de l'offre est la version en ligne (vrai si aucune n'est donnée)
     */
    record Disponibilite(UUID coursId, UUID uniteId, StatutUnite statut, Integer versionEnLigne, boolean aJour) {
    }

    /** @param badges « reconnue » et « certifiante », deux statuts distincts (TE-09-08) */
    record FichePublique(Cours cours, VersionCours version, BadgesCours badges) {

        public FichePublique(Cours cours, VersionCours version) {
            this(cours, version, BadgesCours.aucun());
        }
    }

    /**
     * @param texte       pour un texte
     * @param url         pour un lien
     * @param lienLecture lien de lecture signé (15 minutes au plus) pour un fichier, délivré par la
     *                    façade fichiers de M9 ; {@code null} si le fichier n'est plus un fichier public
     */
    record ApercuUnite(UUID uniteId, String titre, TypeUnite type, String texte, String url, String lienLecture) {
    }
}
