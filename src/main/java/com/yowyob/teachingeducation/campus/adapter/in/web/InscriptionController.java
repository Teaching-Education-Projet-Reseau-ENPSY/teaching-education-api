package com.yowyob.teachingeducation.campus.adapter.in.web;

import com.yowyob.teachingeducation.campus.application.port.in.GererInscriptionsUseCase;
import com.yowyob.teachingeducation.campus.domain.EtatInscription;
import com.yowyob.teachingeducation.campus.domain.Inscription;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/campus/inscriptions")
@Tag(name = "Campus — Inscriptions", description = "Inscriptions des étudiants aux programmes (CU14)")
public class InscriptionController {

    private final GererInscriptionsUseCase inscriptions;

    public InscriptionController(GererInscriptionsUseCase inscriptions) {
        this.inscriptions = inscriptions;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Inscrire un étudiant à un programme")
    public Mono<InscriptionReponse> inscrire(@Valid @RequestBody InscrireEtudiantRequete requete) {
        return inscriptions.inscrire(new GererInscriptionsUseCase.InscrireEtudiantCommande(requete.etudiantId(), requete.programmeId()))
                .map(InscriptionReponse::de);
    }

    @GetMapping("/programmes/{programmeId}")
    @Operation(summary = "Lister les inscriptions d'un programme")
    public Mono<PageReponse<InscriptionReponse>> listerParProgramme(
            @PathVariable UUID programmeId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return inscriptions.listerParProgramme(programmeId, PageDemandee.de(page, taille))
                .map(p -> p.map(InscriptionReponse::de));
    }

    @PatchMapping("/{inscriptionId}/etat")
    @Operation(summary = "Modifier l'état d'une inscription")
    public Mono<InscriptionReponse> changerEtat(
            @PathVariable UUID inscriptionId, @Valid @RequestBody ChangerEtatInscriptionRequete requete) {
        return inscriptions.changerEtat(inscriptionId, requete.etat()).map(InscriptionReponse::de);
    }

    public record InscrireEtudiantRequete(
            @NotBlank @Size(max = 64) String etudiantId,
            @NotNull UUID programmeId) {
    }

    public record ChangerEtatInscriptionRequete(@NotNull EtatInscription etat) {
    }

    public record InscriptionReponse(
            UUID id, String etudiantId, UUID programmeId, LocalDate dateInscription, EtatInscription etat, Instant creeLe) {
        static InscriptionReponse de(Inscription i) {
            return new InscriptionReponse(i.id(), i.etudiantId(), i.programmeId(), i.dateInscription(), i.etat(), i.creeLe());
        }
    }
}