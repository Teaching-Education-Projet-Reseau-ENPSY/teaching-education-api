package com.yowyob.teachingeducation.catalogue.adapter.in.web;

import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase;
import com.yowyob.teachingeducation.catalogue.domain.EtatVersion;
import com.yowyob.teachingeducation.catalogue.domain.FiltreEdition;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Cours privés de l'institution courante (en-tête {@code X-Institution-Id}). Leur validation par
 * l'administrateur de l'institution (RF-CTN-02) passe par {@link ModerationController} : file
 * {@code GET /api/catalogue/moderation/campus/cours}, puis publication ou refus.
 */
@RestController
@RequestMapping("/api/catalogue/campus/cours")
@Tag(name = "Catalogue — campus", description = "Cours privés d'une institution")
public class CoursCampusController {

    private final GererCoursUseCase cours;

    public CoursCampusController(GererCoursUseCase cours) {
        this.cours = cours;
    }

    @GetMapping
    @Operation(summary = "Cours de l'institution, dernière version de chacun : tous (administrateur) ou les siens "
            + "(formateur), filtrables par état")
    public Mono<PageReponse<ResumeReponse.Edition>> lister(@RequestParam(required = false) EtatVersion etat,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return cours.coursDuCampus(new FiltreEdition(etat, null), PageDemandee.de(page, taille)).map(p -> p.map(ResumeReponse.Edition::de));
    }
}
