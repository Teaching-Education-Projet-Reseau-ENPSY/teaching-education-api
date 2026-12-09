package com.yowyob.teachingeducation.evaluation.adapter.in.web;

import com.yowyob.teachingeducation.evaluation.application.port.in.GererReferentielAcademiqueUseCase;
import com.yowyob.teachingeducation.evaluation.application.port.in.GererReglementsNotesUseCase;
import com.yowyob.teachingeducation.evaluation.domain.ReglementNotes;
import com.yowyob.teachingeducation.evaluation.domain.StructureSemestre;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/evaluation")
@Tag(name = "Évaluation", description = "Règlements de notes, référentiel semestre, devoirs, évaluations, notes et bulletins")
public class ReglementReferentielController {

    private final GererReglementsNotesUseCase reglements;
    private final GererReferentielAcademiqueUseCase referentiel;

    public ReglementReferentielController(
            GererReglementsNotesUseCase reglements,
            GererReferentielAcademiqueUseCase referentiel) {
        this.reglements = reglements;
        this.referentiel = referentiel;
    }

    @PostMapping("/reglements")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer une nouvelle version de règlement de notes pour une version de programme")
    public Mono<ReglementNotesReponse> creerReglement(@Valid @RequestBody CreerReglementNotesRequete requete) {
        return reglements.creerVersion(new GererReglementsNotesUseCase.CreerReglementCommande(
                        requete.programmeVersionId(),
                        requete.seuilValidation(),
                        requete.compensationAutorisee(),
                        requete.regleRattrapage(),
                        requete.absenceNonJustifieeVautZero()))
                .map(ReglementNotesReponse::de);
    }

    @GetMapping("/reglements/programmes/{programmeVersionId}")
    @Operation(summary = "Lister les versions du règlement de notes d'une version de programme")
    public Mono<PageReponse<ReglementNotesReponse>> listerReglements(
            @PathVariable UUID programmeVersionId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return reglements.listerVersions(programmeVersionId, PageDemandee.de(page, taille))
                .map(p -> p.map(ReglementNotesReponse::de));
    }

    @GetMapping("/reglements/{reglementId}")
    @Operation(summary = "Consulter une version précise de règlement de notes")
    public Mono<ReglementNotesReponse> consulterReglement(@PathVariable UUID reglementId) {
        return reglements.consulter(reglementId).map(ReglementNotesReponse::de);
    }

    @PutMapping("/referentiel/programmes/{programmeVersionId}/semestres/{semestreId}")
    @Operation(summary = "Synchroniser la structure académique d'un semestre (UE, crédits, matières, coefficients)")
    public Mono<StructureSemestreReponse> synchroniserSemestre(
            @PathVariable UUID programmeVersionId,
            @PathVariable UUID semestreId,
            @Valid @RequestBody StructureSemestreRequete requete) {
        List<GererReferentielAcademiqueUseCase.UeCommande> ues = requete.ues().stream()
                .map(u -> new GererReferentielAcademiqueUseCase.UeCommande(
                        u.ueId(), u.code(), u.libelle(), u.credits(),
                        u.matieres().stream()
                                .map(m -> new GererReferentielAcademiqueUseCase.MatiereCommande(
                                        m.matiereId(), m.code(), m.libelle(), m.coefficient()))
                                .toList()))
                .toList();
        return referentiel.synchroniserSemestre(new GererReferentielAcademiqueUseCase.SynchroniserSemestreCommande(
                        programmeVersionId, semestreId, requete.libelle(),
                        requete.cloture() != null && requete.cloture(), ues))
                .map(StructureSemestreReponse::de);
    }

    @PostMapping("/referentiel/semestres/{semestreId}/cloturer")
    @Operation(summary = "Clôturer un semestre pour permettre l'émission des bulletins")
    public Mono<StructureSemestreReponse> cloturerSemestre(@PathVariable UUID semestreId) {
        return referentiel.cloturerSemestre(semestreId).map(StructureSemestreReponse::de);
    }

    public record CreerReglementNotesRequete(
            @NotNull(message = "La version de programme est obligatoire.") UUID programmeVersionId,
            @DecimalMin("0.00") @DecimalMax("20.00") BigDecimal seuilValidation,
            Boolean compensationAutorisee,
            ReglementNotes.RegleRattrapage regleRattrapage,
            Boolean absenceNonJustifieeVautZero) {
    }

    public record ReglementNotesReponse(
            UUID id,
            UUID programmeVersionId,
            int version,
            BigDecimal seuilValidation,
            boolean compensationAutorisee,
            String regleRattrapage,
            boolean absenceNonJustifieeVautZero,
            String creePar,
            Instant creeLe) {

        static ReglementNotesReponse de(ReglementNotes r) {
            return new ReglementNotesReponse(r.id(), r.programmeVersionId(), r.version(), r.seuilValidation(),
                    r.compensationAutorisee(), r.regleRattrapage().name(), r.absenceNonJustifieeVautZero(),
                    r.creePar(), r.creeLe());
        }
    }

    public record StructureSemestreRequete(
            @NotBlank(message = "Le libellé est obligatoire.") @Size(max = 120) String libelle,
            Boolean cloture,
            @NotEmpty(message = "Au moins une UE est obligatoire.") @Valid List<UeRequete> ues) {
    }

    public record UeRequete(
            @NotNull UUID ueId,
            @NotBlank @Size(max = 30) String code,
            @NotBlank @Size(max = 150) String libelle,
            @Min(1) int credits,
            @NotEmpty @Valid List<MatiereRequete> matieres) {
    }

    public record MatiereRequete(
            @NotNull UUID matiereId,
            @NotBlank @Size(max = 30) String code,
            @NotBlank @Size(max = 150) String libelle,
            @NotNull @DecimalMin(value = "0.0001") BigDecimal coefficient) {
    }

    public record StructureSemestreReponse(
            UUID programmeVersionId,
            UUID semestreId,
            String libelle,
            boolean cloture,
            List<UeReponse> ues) {

        static StructureSemestreReponse de(StructureSemestre s) {
            return new StructureSemestreReponse(s.programmeVersionId(), s.semestreId(), s.libelle(), s.cloture(),
                    s.ues().stream()
                            .map(u -> new UeReponse(u.ueId(), u.code(), u.libelle(), u.credits(),
                                    u.matieres().stream()
                                            .map(m -> new MatiereReponse(
                                                    m.matiereId(), m.code(), m.libelle(), m.coefficient()))
                                            .toList()))
                            .toList());
        }
    }

    public record UeReponse(UUID ueId, String code, String libelle, int credits, List<MatiereReponse> matieres) {
    }

    public record MatiereReponse(UUID matiereId, String code, String libelle, BigDecimal coefficient) {
    }
}
