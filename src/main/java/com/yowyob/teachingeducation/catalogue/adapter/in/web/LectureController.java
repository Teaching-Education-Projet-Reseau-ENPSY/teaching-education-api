package com.yowyob.teachingeducation.catalogue.adapter.in.web;

import com.yowyob.teachingeducation.catalogue.application.port.in.LireUniteUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.in.LireUniteUseCase.UniteLue;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Lecture d'une unité par qui en a le droit (TE-08-10) : achat, inscription, classe, co-formateur ou
 * son propre cours. Unité d'un cours de campus : en-tête {@code X-Institution-Id}.
 */
@RestController
@RequestMapping("/api/catalogue/lecture")
@Tag(name = "Catalogue — lecture")
public class LectureController {

    private final LireUniteUseCase lecture;

    public LectureController(LireUniteUseCase lecture) {
        this.lecture = lecture;
    }

    @GetMapping("/unites/{uniteId}")
    @Operation(summary = "Lire une unité : contenu de la dernière version publiée et lien de lecture signé ; "
            + "403 avec le motif de refus du module acces")
    public Mono<UniteLue> lire(@PathVariable UUID uniteId) {
        return lecture.lire(uniteId);
    }
}
