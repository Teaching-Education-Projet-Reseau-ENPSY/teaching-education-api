package com.yowyob.teachingeducation.campus.adapter.in.web;

import com.yowyob.teachingeducation.campus.application.port.in.GererProgrammesUseCase;
import com.yowyob.teachingeducation.campus.domain.EtatProgramme;
import com.yowyob.teachingeducation.campus.domain.Matiere;
import com.yowyob.teachingeducation.campus.domain.Programme;
import com.yowyob.teachingeducation.campus.domain.UniteEnseignement;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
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
@RequestMapping("/api/campus/programmes")
@Tag(name = "Campus — Programmes & UE", description = "Gestion des programmes, unités d'enseignement et matières (M4)")
public class ProgrammeController {

    private final GererProgrammesUseCase programmes;

    public ProgrammeController(GererProgrammesUseCase programmes) {
        this.programmes = programmes;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un programme (administrateur)")
    public Mono<ProgrammeReponse> creerProgramme(@Valid @RequestBody CreerProgrammeRequete requete) {
        return programmes.creerProgramme(new GererProgrammesUseCase.CreerProgrammeCommande(requete.intitule(), requete.annee()))
                .map(ProgrammeReponse::de);
    }

    @GetMapping
    @Operation(summary = "Lister les programmes de l'institution")
    public Mono<PageReponse<ProgrammeReponse>> listerProgrammes(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return programmes.listerProgrammes(PageDemandee.de(page, taille)).map(p -> p.map(ProgrammeReponse::de));
    }

    @GetMapping("/{programmeId}")
    @Operation(summary = "Consulter un programme")
    public Mono<ProgrammeReponse> consulterProgramme(@PathVariable UUID programmeId) {
        return programmes.consulterProgramme(programmeId).map(ProgrammeReponse::de);
    }

    @PatchMapping("/{programmeId}/publication")
    @Operation(summary = "Publier un programme (administrateur)")
    public Mono<ProgrammeReponse> publierProgramme(@PathVariable UUID programmeId) {
        return programmes.publierProgramme(programmeId).map(ProgrammeReponse::de);
    }

    @PostMapping("/{programmeId}/ues")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Ajouter une unité d'enseignement à un programme")
    public Mono<UeReponse> ajouterUe(@PathVariable UUID programmeId, @Valid @RequestBody CreerUeRequete requete) {
        return programmes.ajouterUe(programmeId, new GererProgrammesUseCase.CreerUeCommande(requete.code(), requete.intitule(), requete.credits()))
                .map(UeReponse::de);
    }

    @GetMapping("/{programmeId}/ues")
    @Operation(summary = "Lister les UE d'un programme")
    public Flux<UeReponse> listerUes(@PathVariable UUID programmeId) {
        return programmes.listerUes(programmeId).map(UeReponse::de);
    }

    @PostMapping("/ues/{ueId}/matieres")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Ajouter une matière à une UE")
    public Mono<MatiereReponse> ajouterMatiere(@PathVariable UUID ueId, @Valid @RequestBody CreerMatiereRequete requete) {
        return programmes.ajouterMatiere(ueId, new GererProgrammesUseCase.CreerMatiereCommande(requete.formateurId(), requete.intitule(), requete.coefficient()))
                .map(MatiereReponse::de);
    }

    @GetMapping("/ues/{ueId}/matieres")
    @Operation(summary = "Lister les matières d'une UE")
    public Flux<MatiereReponse> listerMatieres(@PathVariable UUID ueId) {
        return programmes.listerMatieres(ueId).map(MatiereReponse::de);
    }

    public record CreerProgrammeRequete(
            @NotBlank @Size(max = Programme.INTITULE_MAX) String intitule,
            @NotBlank @Size(max = Programme.ANNEE_MAX) String annee) {
    }

    public record ProgrammeReponse(UUID id, String intitule, String annee, int version, EtatProgramme etat, Instant creeLe) {
        static ProgrammeReponse de(Programme p) {
            return new ProgrammeReponse(p.id(), p.intitule(), p.annee(), p.version(), p.etat(), p.creeLe());
        }
    }

    public record CreerUeRequete(
            @NotBlank @Size(max = UniteEnseignement.CODE_MAX) String code,
            @NotBlank @Size(max = UniteEnseignement.INTITULE_MAX) String intitule,
            @Min(1) int credits) {
    }

    public record UeReponse(UUID id, UUID programmeId, String code, String intitule, int credits, Instant creeLe) {
        static UeReponse de(UniteEnseignement ue) {
            return new UeReponse(ue.id(), ue.programmeId(), ue.code(), ue.intitule(), ue.credits(), ue.creeLe());
        }
    }

    public record CreerMatiereRequete(
            @Size(max = 64) String formateurId,
            @NotBlank @Size(max = Matiere.INTITULE_MAX) String intitule,
            @NotNull @DecimalMin("0.01") BigDecimal coefficient) {
    }

    public record MatiereReponse(UUID id, UUID ueId, String formateurId, String intitule, BigDecimal coefficient, Instant creeLe) {
        static MatiereReponse de(Matiere m) {
            return new MatiereReponse(m.id(), m.ueId(), m.formateurId(), m.intitule(), m.coefficient(), m.creeLe());
        }
    }
}