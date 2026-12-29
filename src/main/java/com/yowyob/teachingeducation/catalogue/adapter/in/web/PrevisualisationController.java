package com.yowyob.teachingeducation.catalogue.adapter.in.web;

import com.yowyob.teachingeducation.catalogue.application.port.in.PrevisualiserCoursUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.in.PrevisualiserCoursUseCase.Previsualisation;
import com.yowyob.teachingeducation.catalogue.application.port.in.PrevisualiserCoursUseCase.LienPrevisualisation;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Prévisualisation d'un cours sans publication (TE-08-13) : créée par son équipe, lue sans compte. */
@RestController
@Tag(name = "Catalogue — prévisualisation")
public class PrevisualisationController {

    private final PrevisualiserCoursUseCase previsualisation;

    public PrevisualisationController(PrevisualiserCoursUseCase previsualisation) {
        this.previsualisation = previsualisation;
    }

    @PostMapping("/api/catalogue/cours/{coursId}/previsualisations")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un lien de prévisualisation de la dernière version (auteur, co-formateur ou "
            + "administrateur du campus) ; le jeton n'est montré qu'une fois")
    public Mono<Previsualisation> creer(@PathVariable UUID coursId) {
        return previsualisation.creer(coursId);
    }

    @GetMapping("/api/catalogue/cours/{coursId}/previsualisations")
    @Operation(summary = "Liens de prévisualisation en cours du cours (sans leur jeton), les plus récents d'abord")
    public Flux<LienPrevisualisation> liens(@PathVariable UUID coursId) {
        return previsualisation.liens(coursId);
    }

    @PostMapping("/api/catalogue/cours/{coursId}/previsualisations/{lienId}/revocation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Révoquer un lien de prévisualisation avant son expiration")
    public Mono<Void> revoquer(@PathVariable UUID coursId, @PathVariable UUID lienId) {
        return previsualisation.revoquer(coursId, lienId);
    }

    @GetMapping("/api/public/catalogue/previsualisations/{jeton}")
    @Operation(summary = "Lire une prévisualisation, sans compte ; 404 si le lien est inconnu ou expiré")
    public Mono<RenduReponse> consulter(@PathVariable String jeton) {
        return previsualisation.consulter(jeton)
                .map(r -> new RenduReponse(CoursReponse.de(r.detail(), r.liens()), r.expireLe()));
    }

    public record RenduReponse(CoursReponse cours, Instant expireLe) {
    }
}
