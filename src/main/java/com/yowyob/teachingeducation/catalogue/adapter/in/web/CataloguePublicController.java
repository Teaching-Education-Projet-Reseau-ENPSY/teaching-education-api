package com.yowyob.teachingeducation.catalogue.adapter.in.web;

import com.yowyob.teachingeducation.catalogue.adapter.in.web.FichePubliqueReponse.ApercuReponse;
import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterCatalogueUseCase;
import com.yowyob.teachingeducation.catalogue.domain.ModeDiffusion;
import com.yowyob.teachingeducation.catalogue.domain.Niveau;
import com.yowyob.teachingeducation.catalogue.domain.RechercheCatalogue;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Lecture publique du catalogue, SANS jeton : le préfixe {@code /api/public/} est ouvert par le
 * socle (CONVENTIONS §4). Seules les formations publiques et publiées sont visibles.
 */
@RestController
@RequestMapping("/api/public/catalogue")
@Tag(name = "Catalogue — public", description = "Fiche et aperçus d'une formation, sans compte")
public class CataloguePublicController {

    private final ConsulterCatalogueUseCase catalogue;

    public CataloguePublicController(ConsulterCatalogueUseCase catalogue) {
        this.catalogue = catalogue;
    }

    @GetMapping("/cours")
    @Operation(summary = "Rechercher les formations publiques publiées (plein texte et filtres) ; sans critère, "
            + "les plus récentes d'abord")
    public Mono<PageReponse<ResumeReponse.Publique>> lister(
            @Parameter(description = "Mots-clés cherchés dans le titre, la description et la catégorie") @RequestParam(required = false) String q,
            @Parameter(description = "Code de langue (fr, en…)") @RequestParam(required = false) String langue,
            @Parameter(description = "PUBLIC_GRATUIT ou PUBLIC_PAYANT") @RequestParam(required = false) ModeDiffusion diffusion,
            @Parameter(description = "Catégorie, sans tenir compte de la casse") @RequestParam(required = false) String categorie,
            @Parameter(description = "DEBUTANT, INTERMEDIAIRE ou AVANCE") @RequestParam(required = false) Niveau niveau,
            @Parameter(description = "Identifiant de l'auteur") @RequestParam(required = false) String auteur,
            @Parameter(description = "true : formations reconnues seulement") @RequestParam(required = false) Boolean reconnue,
            @Parameter(description = "true : formations certifiantes seulement") @RequestParam(required = false) Boolean certifiante,
            @Parameter(description = "Formations certifiées par cette institution") @RequestParam(required = false) UUID institution,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return Mono.fromCallable(() -> new RechercheCatalogue(q, langue, diffusion, categorie, niveau, auteur, reconnue,
                        certifiante, institution))
                .flatMap(criteres -> catalogue.publiees(criteres, PageDemandee.de(page, taille)))
                .map(p -> p.map(ResumeReponse.Publique::de));
    }

    @GetMapping("/auteurs/{auteurId}/cours")
    @Operation(summary = "Profil public d'un auteur : ses formations publiques publiées, les plus récentes d'abord")
    public Mono<PageReponse<ResumeReponse.Publique>> deAuteur(@PathVariable String auteurId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return Mono.fromCallable(() -> RechercheCatalogue.toutes().deAuteur(auteurId))
                .flatMap(criteres -> catalogue.publiees(criteres, PageDemandee.de(page, taille)))
                .map(p -> p.map(ResumeReponse.Publique::de));
    }

    @GetMapping("/categories")
    @Operation(summary = "Catégories des formations publiées, avec leur nombre de formations, les plus fournies d'abord")
    public Mono<List<CategorieReponse>> categories() {
        return catalogue.categories().map(c -> new CategorieReponse(c.categorie(), c.formations())).collectList();
    }

    @GetMapping("/cours/{coursId}")
    @Operation(summary = "Fiche d'une formation publiée : descriptif et plan, sans contenu")
    public Mono<FichePubliqueReponse> fiche(@PathVariable UUID coursId) {
        return catalogue.fiche(coursId).map(FichePubliqueReponse::de);
    }

    @GetMapping("/cours/{coursId}/unites/{uniteId}/apercu")
    @Operation(summary = "Contenu d'une unité proposée en aperçu libre")
    public Mono<ApercuReponse> apercu(@PathVariable UUID coursId, @PathVariable UUID uniteId) {
        return catalogue.apercu(coursId, uniteId).map(ApercuReponse::de);
    }

    @GetMapping("/cours/{coursId}/unites/{uniteId}/disponibilite")
    @Operation(summary = "Disponibilité d'une unité (TE-09-11) : DISPONIBLE, RETIREE ou SUPPRIMEE, et si la "
            + "version de l'offre est la version en ligne")
    public Mono<ConsulterCatalogueUseCase.Disponibilite> disponibilite(@PathVariable UUID coursId,
            @PathVariable UUID uniteId,
            @Parameter(description = "Version de l'offre connue de l'appelant") @RequestParam(required = false) Integer version) {
        return catalogue.disponibilite(coursId, uniteId, version);
    }

    public record CategorieReponse(String categorie, long formations) {
    }
}
