package com.yowyob.teachingeducation.campus.adapter.in.web;

import com.yowyob.teachingeducation.campus.application.port.in.GererClassesVirtuellesUseCase;
import com.yowyob.teachingeducation.campus.domain.ClasseMembre;
import com.yowyob.teachingeducation.campus.domain.ClasseVirtuelle;
import com.yowyob.teachingeducation.campus.domain.RoleClasse;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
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
@RequestMapping("/api/campus/classes")
@Tag(name = "Campus — Classes Virtuelles", description = "Gestion des classes virtuelles et de leurs membres (CU15)")
public class ClasseVirtuelleController {

    private final GererClassesVirtuellesUseCase classes;

    public ClasseVirtuelleController(GererClassesVirtuellesUseCase classes) {
        this.classes = classes;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer une classe virtuelle")
    public Mono<ClasseVirtuelleReponse> creerClasse(@Valid @RequestBody CreerClasseRequete requete) {
        return classes.creerClasse(new GererClassesVirtuellesUseCase.CreerClasseCommande(
                        requete.nom(), requete.anneeAcademique(), requete.programmeId(), requete.matiereId()))
                .map(ClasseVirtuelleReponse::de);
    }

    @GetMapping
    @Operation(summary = "Lister les classes virtuelles de l'institution")
    public Mono<PageReponse<ClasseVirtuelleReponse>> listerClasses(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return classes.listerClasses(PageDemandee.de(page, taille)).map(p -> p.map(ClasseVirtuelleReponse::de));
    }

    @GetMapping("/{classeId}")
    @Operation(summary = "Consulter une classe virtuelle")
    public Mono<ClasseVirtuelleReponse> consulterClasse(@PathVariable UUID classeId) {
        return classes.consulterClasse(classeId).map(ClasseVirtuelleReponse::de);
    }

    @PatchMapping("/{classeId}/archivage")
    @Operation(summary = "Archiver une classe virtuelle")
    public Mono<ClasseVirtuelleReponse> archiverClasse(@PathVariable UUID classeId) {
        return classes.archiverClasse(classeId).map(ClasseVirtuelleReponse::de);
    }

    @PostMapping("/{classeId}/membres")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Ajouter un membre ou formateur à une classe virtuelle")
    public Mono<ClasseMembreReponse> ajouterMembre(
            @PathVariable UUID classeId, @Valid @RequestBody AjouterMembreRequete requete) {
        return classes.ajouterMembre(classeId, new GererClassesVirtuellesUseCase.AjouterMembreCommande(requete.utilisateurId(), requete.role()))
                .map(ClasseMembreReponse::de);
    }

    @GetMapping("/{classeId}/membres")
    @Operation(summary = "Lister les membres d'une classe virtuelle")
    public Flux<ClasseMembreReponse> listerMembres(@PathVariable UUID classeId) {
        return classes.listerMembres(classeId).map(ClasseMembreReponse::de);
    }

    @DeleteMapping("/{classeId}/membres/{membreId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Retirer un membre d'une classe virtuelle")
    public Mono<Void> retirerMembre(@PathVariable UUID classeId, @PathVariable UUID membreId) {
        return classes.retirerMembre(classeId, membreId);
    }

    public record CreerClasseRequete(
            @NotBlank @Size(max = ClasseVirtuelle.NOM_MAX) String nom,
            @NotBlank @Size(max = ClasseVirtuelle.ANNEE_MAX) String anneeAcademique,
            UUID programmeId,
            UUID matiereId) {
    }

    public record ClasseVirtuelleReponse(
            UUID id, String nom, String anneeAcademique, boolean archivee, UUID programmeId, UUID matiereId, Instant creeLe) {
        static ClasseVirtuelleReponse de(ClasseVirtuelle c) {
            return new ClasseVirtuelleReponse(c.id(), c.nom(), c.anneeAcademique(), c.archivee(), c.programmeId(), c.matiereId(), c.creeLe());
        }
    }

    public record AjouterMembreRequete(
            @NotBlank @Size(max = 64) String utilisateurId,
            @NotNull RoleClasse role) {
    }

    public record ClasseMembreReponse(UUID id, UUID classeId, String utilisateurId, RoleClasse role, Instant creeLe) {
        static ClasseMembreReponse de(ClasseMembre m) {
            return new ClasseMembreReponse(m.id(), m.classeId(), m.utilisateurId(), m.role(), m.creeLe());
        }
    }
}