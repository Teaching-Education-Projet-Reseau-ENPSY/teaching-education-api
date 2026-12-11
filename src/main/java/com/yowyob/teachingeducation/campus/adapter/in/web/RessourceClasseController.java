package com.yowyob.teachingeducation.campus.adapter.in.web;

import com.yowyob.teachingeducation.campus.application.port.in.GererRessourcesClasseUseCase;
import com.yowyob.teachingeducation.campus.domain.EtatRessource;
import com.yowyob.teachingeducation.campus.domain.RessourceClasse;
import com.yowyob.teachingeducation.campus.domain.TypeRessource;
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
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/campus/classes/{classeId}/ressources")
@Tag(name = "Campus — Ressources de Classe", description = "Supports de cours, TD, TP et devoirs d'une classe virtuelle (CU16, CU18)")
public class RessourceClasseController {

    private final GererRessourcesClasseUseCase ressources;

    public RessourceClasseController(GererRessourcesClasseUseCase ressources) {
        this.ressources = ressources;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Ajouter une ressource pédagogique à une classe")
    public Mono<RessourceClasseReponse> ajouterRessource(
            @PathVariable UUID classeId, @Valid @RequestBody CreerRessourceRequete requete) {
        return ressources.ajouterRessource(classeId, new GererRessourcesClasseUseCase.CreerRessourceCommande(
                        requete.titre(), requete.type(), requete.echeance(), requete.fichierId()))
                .map(RessourceClasseReponse::de);
    }

    @GetMapping
    @Operation(summary = "Lister les ressources d'une classe")
    public Mono<PageReponse<RessourceClasseReponse>> listerRessources(
            @PathVariable UUID classeId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return ressources.listerRessources(classeId, PageDemandee.de(page, taille))
                .map(p -> p.map(RessourceClasseReponse::de));
    }

    @PatchMapping("/{ressourceId}/publication")
    @Operation(summary = "Publier une ressource pédagogique")
    public Mono<RessourceClasseReponse> publierRessource(@PathVariable UUID classeId, @PathVariable UUID ressourceId) {
        return ressources.publierRessource(classeId, ressourceId).map(RessourceClasseReponse::de);
    }

    @DeleteMapping("/{ressourceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer une ressource pédagogique")
    public Mono<Void> supprimerRessource(@PathVariable UUID classeId, @PathVariable UUID ressourceId) {
        return ressources.supprimerRessource(classeId, ressourceId);
    }

    public record CreerRessourceRequete(
            @NotBlank @Size(max = RessourceClasse.TITRE_MAX) String titre,
            @NotNull TypeRessource type,
            LocalDate echeance,
            @Size(max = 255) String fichierId) {
    }

    public record RessourceClasseReponse(
            UUID id,
            UUID classeId,
            String titre,
            TypeRessource type,
            EtatRessource etat,
            int version,
            LocalDate echeance,
            String fichierId,
            Instant creeLe) {
        static RessourceClasseReponse de(RessourceClasse r) {
            return new RessourceClasseReponse(
                    r.id(), r.classeId(), r.titre(), r.type(), r.etat(), r.version(), r.echeance(), r.fichierId(), r.creeLe());
        }
    }
}
