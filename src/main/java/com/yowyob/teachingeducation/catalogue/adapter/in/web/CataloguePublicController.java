package com.yowyob.teachingeducation.catalogue.adapter.in.web;

import com.yowyob.teachingeducation.catalogue.adapter.in.web.FichePubliqueReponse.ApercuReponse;
import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterCatalogueUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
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
@RequestMapping("/api/public/catalogue/cours")
@Tag(name = "Catalogue — public", description = "Fiche et aperçus d'une formation, sans compte")
public class CataloguePublicController {

    private final ConsulterCatalogueUseCase catalogue;

    public CataloguePublicController(ConsulterCatalogueUseCase catalogue) {
        this.catalogue = catalogue;
    }

    @GetMapping
    @Operation(summary = "Formations publiques publiées, de la plus récente à la plus ancienne (recherche : à venir)")
    public Mono<PageReponse<ResumeReponse.Publique>> lister(@RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return catalogue.publiees(PageDemandee.de(page, taille)).map(p -> p.map(ResumeReponse.Publique::de));
    }

    @GetMapping("/{coursId}")
    @Operation(summary = "Fiche d'une formation publiée : descriptif et plan, sans contenu")
    public Mono<FichePubliqueReponse> fiche(@PathVariable UUID coursId) {
        return catalogue.fiche(coursId).map(FichePubliqueReponse::de);
    }

    @GetMapping("/{coursId}/unites/{uniteId}/apercu")
    @Operation(summary = "Contenu d'une unité proposée en aperçu libre")
    public Mono<ApercuReponse> apercu(@PathVariable UUID coursId, @PathVariable UUID uniteId) {
        return catalogue.apercu(coursId, uniteId).map(ApercuReponse::de);
    }
}
