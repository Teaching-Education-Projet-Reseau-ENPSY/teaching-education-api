package com.yowyob.teachingeducation.catalogue.adapter.in.web;

import com.yowyob.teachingeducation.catalogue.application.port.in.LireContenusUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.in.ModererCoursUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Décision sur les versions soumises à la revue. Cours public : administrateur de la plateforme.
 * Cours de campus : administrateur de l'institution (en-tête {@code X-Institution-Id}). Un cours
 * sur lequel on ne peut pas décider est « introuvable » (404).
 */
@RestController
@RequestMapping("/api/catalogue/moderation")
@Tag(name = "Catalogue — modération", description = "Publier, refuser ou retirer une version de cours")
public class ModerationController {

    private final ModererCoursUseCase moderation;
    private final LireContenusUseCase contenus;

    public ModerationController(ModererCoursUseCase moderation, LireContenusUseCase contenus) {
        this.moderation = moderation;
        this.contenus = contenus;
    }

    @GetMapping("/cours")
    @Operation(summary = "Cours publics en revue, du plus ancien au plus récent (administrateur de la plateforme)")
    public Mono<PageReponse<ResumeReponse.Moderation>> enRevue(@RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return moderation.enRevue(PageDemandee.de(page, taille)).map(p -> p.map(ResumeReponse.Moderation::de));
    }

    @GetMapping("/campus/cours")
    @Operation(summary = "Cours de l'institution en attente de validation (administrateur d'institution, X-Institution-Id)")
    public Mono<PageReponse<ResumeReponse.Moderation>> enRevueDuCampus(@RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return moderation.enRevueDuCampus(PageDemandee.de(page, taille)).map(p -> p.map(ResumeReponse.Moderation::de));
    }

    @GetMapping("/cours/{coursId}")
    @Operation(summary = "Examiner la version en revue, contenus compris, avec un lien de lecture de 15 minutes par "
            + "fichier")
    public Mono<CoursReponse> examiner(@PathVariable UUID coursId) {
        return moderation.examiner(coursId)
                .flatMap(d -> contenus.liensDeLecture(d).map(liens -> CoursReponse.de(d, liens)));
    }

    @PostMapping("/cours/{coursId}/publication")
    @Operation(summary = "Publier la version en revue (révision examinée facultative : 409 REVISION_DEPASSEE si "
            + "elle a changé) ; l'ancienne version publiée est remplacée ; publie catalogue.revue.decidee et, "
            + "pour un cours public, catalogue.cours.publie")
    public Mono<CoursReponse> publier(@PathVariable UUID coursId,
            @RequestBody(required = false) PublicationRequete r) {
        return moderation.publier(coursId, r == null ? null : r.revision()).map(CoursReponse::de);
    }

    @PostMapping("/cours/{coursId}/refus")
    @Operation(summary = "Refuser la version en revue, avec motif (révision examinée facultative) ; l'auteur la "
            + "corrige puis la soumet de nouveau ; publie catalogue.revue.decidee")
    public Mono<CoursReponse> refuser(@PathVariable UUID coursId, @Valid @RequestBody RefusRequete r) {
        return moderation.refuser(coursId, r.motif(), r.revision()).map(CoursReponse::de);
    }

    @PostMapping("/cours/{coursId}/retrait")
    @Operation(summary = "Retirer la version publiée, avec motif ; publie catalogue.cours.retire")
    public Mono<CoursReponse> retirer(@PathVariable UUID coursId, @Valid @RequestBody MotifRequete r) {
        return moderation.retirer(coursId, r.motif()).map(CoursReponse::de);
    }

    public record MotifRequete(
            @NotBlank(message = "Le motif est obligatoire.") @Size(max = VersionCours.MOTIF_MAX) String motif) {
    }

    /** @param revision révision de la version examinée ({@code version.revision} de l'examen), facultative */
    public record PublicationRequete(Long revision) {
    }

    public record RefusRequete(
            @NotBlank(message = "Le motif est obligatoire.") @Size(max = VersionCours.MOTIF_MAX) String motif,
            Long revision) {
    }
}
