package com.yowyob.teachingeducation.campus.adapter.in.web;

import com.yowyob.teachingeducation.campus.application.service.ProgrammeCoursService;
import com.yowyob.teachingeducation.campus.domain.ProgrammeCours;
import io.swagger.v3.oas.annotations.Operation;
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
    @Operation(summary = "Lier un cours publié du catalogue à un programme en brouillon")
    public Mono<ProgrammeCoursReponse> ajouterCours(
            @PathVariable UUID programmeId,
            @Valid @RequestBody LierCoursRequete requete) {
        return service.ajouterCours(programmeId, requete.coursId())
                .map(ProgrammeCoursReponse::de);
    }

    @GetMapping
    @Operation(summary = "Lister les cours liés à une version de programme")
    public Flux<ProgrammeCoursReponse> listerCours(@PathVariable UUID programmeId) {
        return service.listerCours(programmeId)
                .map(ProgrammeCoursReponse::de);
    }

    @DeleteMapping("/{coursId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Retirer le lien entre un cours et un programme en brouillon")
    public Mono<Void> retirerCours(
            @PathVariable UUID programmeId,
            @PathVariable UUID coursId) {
        return service.retirerCours(programmeId, coursId);
    }

    public record LierCoursRequete(@NotNull UUID coursId) {
    }

    public record ProgrammeCoursReponse(UUID id, UUID institutionId, UUID programmeId, UUID coursId) {
        public static ProgrammeCoursReponse de(ProgrammeCours lien) {
            return new ProgrammeCoursReponse(lien.id(), lien.institutionId(), lien.programmeId(), lien.coursId());
        }
    }
}