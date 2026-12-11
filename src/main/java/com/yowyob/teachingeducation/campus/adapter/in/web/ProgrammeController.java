package com.yowyob.teachingeducation.campus.adapter.in.web;

import com.yowyob.teachingeducation.campus.application.port.in.GererProgrammesUseCase;
import com.yowyob.teachingeducation.campus.domain.Matiere;
import com.yowyob.teachingeducation.campus.domain.Programme;
import com.yowyob.teachingeducation.campus.domain.UniteEnseignement;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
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
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/campus")
class ProgrammeController {

    private final GererProgrammesUseCase programmes;

    ProgrammeController(GererProgrammesUseCase programmes) {
        this.programmes = programmes;
    }

    @PostMapping("/programmes")
    @ResponseStatus(HttpStatus.CREATED)
    Mono<Programme> creerProgramme(@Valid @RequestBody CreerProgrammeRequete requete) {
        return programmes.creerProgramme(
                new GererProgrammesUseCase.CreerProgrammeCommande(requete.intitule(), requete.annee()));
    }

    @GetMapping("/programmes")
    Mono<PageReponse<Programme>> listerProgrammes(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille) {
        return programmes.listerProgrammes(PageDemandee.de(page, taille));
    }

    @GetMapping("/programmes/{programmeId}")
    Mono<Programme> consulterProgramme(@PathVariable UUID programmeId) {
        return programmes.consulterProgramme(programmeId);
    }

    @PatchMapping("/programmes/{programmeId}/publication")
    Mono<Programme> publierProgramme(@PathVariable UUID programmeId) {
        return programmes.publierProgramme(programmeId);
    }

    @PostMapping("/programmes/{programmeId}/nouvelle-version")
    @ResponseStatus(HttpStatus.CREATED)
    Mono<Programme> creerNouvelleVersion(
            @PathVariable UUID programmeId,
            @RequestBody(required = false) NouvelleVersionRequete requete) {
        return programmes.creerNouvelleVersion(
                programmeId,
                requete == null
                        ? null
                        : new GererProgrammesUseCase.NouvelleVersionCommande(requete.intitule(), requete.annee()));
    }

    @PostMapping("/programmes/{programmeId}/ues")
    @ResponseStatus(HttpStatus.CREATED)
    Mono<UniteEnseignement> ajouterUe(
            @PathVariable UUID programmeId, @Valid @RequestBody CreerUeRequete requete) {
        return programmes.ajouterUe(
                programmeId,
                new GererProgrammesUseCase.CreerUeCommande(requete.code(), requete.intitule(), requete.credits()));
    }

    @GetMapping("/programmes/{programmeId}/ues")
    Flux<UniteEnseignement> listerUes(@PathVariable UUID programmeId) {
        return programmes.listerUes(programmeId);
    }

    @PostMapping("/ues/{ueId}/matieres")
    @ResponseStatus(HttpStatus.CREATED)
    Mono<Matiere> ajouterMatiere(
            @PathVariable UUID ueId, @Valid @RequestBody CreerMatiereRequete requete) {
        return programmes.ajouterMatiere(
                ueId,
                new GererProgrammesUseCase.CreerMatiereCommande(
                        requete.formateurId(), requete.intitule(), requete.coefficient()));
    }

    @GetMapping("/ues/{ueId}/matieres")
    Flux<Matiere> listerMatieres(@PathVariable UUID ueId) {
        return programmes.listerMatieres(ueId);
    }

    record CreerProgrammeRequete(
            @NotBlank @Size(max = Programme.INTITULE_MAX) String intitule,
            @NotBlank @Size(max = Programme.ANNEE_MAX) String annee) {
    }

    record NouvelleVersionRequete(
            @Size(max = Programme.INTITULE_MAX) String intitule,
            @Size(max = Programme.ANNEE_MAX) String annee) {
    }

    record CreerUeRequete(
            @NotBlank @Size(max = UniteEnseignement.CODE_MAX) String code,
            @NotBlank @Size(max = UniteEnseignement.INTITULE_MAX) String intitule,
            @Min(1) int credits) {
    }

    record CreerMatiereRequete(
            String formateurId,
            @NotBlank @Size(max = Matiere.INTITULE_MAX) String intitule,
            @NotNull @DecimalMin(value = "0.01") BigDecimal coefficient) {
    }
}