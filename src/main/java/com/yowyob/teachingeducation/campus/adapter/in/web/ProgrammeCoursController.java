package com.yowyob.teachingeducation.campus.adapter.in.web;

import com.yowyob.teachingeducation.campus.application.service.ProgrammeCoursService;
import com.yowyob.teachingeducation.campus.domain.ProgrammeCours;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/campus/programmes/{programmeId}/cours")
public class ProgrammeCoursController {

    private final ProgrammeCoursService service;

    public ProgrammeCoursController(ProgrammeCoursService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<ProgrammeCours> ajouterCours(
            @PathVariable UUID programmeId,
            @Valid @RequestBody LierCoursRequete requete) {
        return service.ajouterCours(programmeId, requete.coursId());
    }

    @GetMapping
    public Flux<ProgrammeCours> listerCours(@PathVariable UUID programmeId) {
        return service.listerCours(programmeId);
    }

    @DeleteMapping("/{coursId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> retirerCours(
            @PathVariable UUID programmeId,
            @PathVariable UUID coursId) {
        return service.retirerCours(programmeId, coursId);
    }

    public record LierCoursRequete(@NotNull UUID coursId) {
    }
}