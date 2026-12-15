package com.yowyob.teachingeducation.catalogue.application.port.in;

import com.yowyob.teachingeducation.catalogue.domain.Cours;
import com.yowyob.teachingeducation.catalogue.domain.ResumeCours;
import com.yowyob.teachingeducation.catalogue.domain.TypeUnite;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Lecture PUBLIQUE d'une formation, sans compte (RF-VTE-01). Seules les formations publiques
 * (gratuites ou payantes) dont une version est publiée sont visibles : un cours privé campus, un
 * brouillon, un cours en revue ou retiré répondent tous « introuvable » (RNF-06).
 */
public interface ConsulterCatalogueUseCase {

    /** Formations publiques publiées, de la plus récente à la plus ancienne (recherche : à venir). */
    Mono<PageReponse<ResumeCours>> publiees(PageDemandee page);

    /** Fiche : descriptif et plan (sections, unités). Aucun contenu n'y figure. */
    Mono<FichePublique> fiche(UUID coursId);

    /** Contenu d'une unité marquée « aperçu libre » ; 404 pour toute autre unité. */
    Mono<ApercuUnite> apercu(UUID coursId, UUID uniteId);

    record FichePublique(Cours cours, VersionCours version) {
    }

    /**
     * @param texte       pour un texte
     * @param url         pour un lien
     * @param lienLecture lien de lecture signé et temporaire pour un fichier ; {@code null} tant que
     *                    la façade fichiers du module plateforme n'est pas disponible
     */
    record ApercuUnite(UUID uniteId, String titre, TypeUnite type, String texte, String url, String lienLecture) {
    }
}
