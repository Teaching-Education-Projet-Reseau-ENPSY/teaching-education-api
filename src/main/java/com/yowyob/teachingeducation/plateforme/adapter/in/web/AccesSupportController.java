package com.yowyob.teachingeducation.plateforme.adapter.in.web;

import com.yowyob.teachingeducation.plateforme.application.port.in.GererAccesSupportUseCase;
import com.yowyob.teachingeducation.plateforme.domain.AccesSupport;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/plateforme/support")
@Tag(name = "Plateforme — accès de support", description = "CU45, CU46")
public class AccesSupportController {

    private final GererAccesSupportUseCase support;

    public AccesSupportController(GererAccesSupportUseCase support) {
        this.support = support;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "L'administrateur de la plateforme demande un accès (24 h max)")
    public Mono<AccesReponse> demander(@Valid @RequestBody DemandeRequete requete, ServerHttpRequest http) {
        return support.demander(requete.institutionId(), requete.motif(), requete.notesAutorisees(),
                requete.copiesAutorisees(), Adresses.ip(http)).map(AccesReponse::de);
    }

    @PostMapping("/{accesId}/acceptation")
    @Operation(summary = "L'administrateur d'institution accepte")
    public Mono<AccesReponse> accepter(@PathVariable UUID accesId, ServerHttpRequest http) {
        return support.accepter(accesId, Adresses.ip(http)).map(AccesReponse::de);
    }

    @PostMapping("/{accesId}/refus")
    public Mono<AccesReponse> refuser(@PathVariable UUID accesId, ServerHttpRequest http) {
        return support.refuser(accesId, Adresses.ip(http)).map(AccesReponse::de);
    }

    @PostMapping("/{accesId}/fermeture")
    @Operation(summary = "Fermeture anticipée par le demandeur ou l'administrateur de l'institution")
    public Mono<AccesReponse> fermer(@PathVariable UUID accesId, ServerHttpRequest http) {
        return support.fermer(accesId, Adresses.ip(http)).map(AccesReponse::de);
    }

    @GetMapping
    @Operation(summary = "Demandes concernant l'institution courante")
    public Mono<PageReponse<AccesReponse>> lister(@RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return support.lister(PageDemandee.de(page, taille)).map(p -> p.map(AccesReponse::de));
    }

    @GetMapping("/demandes")
    @Operation(summary = "Demandes de l'administrateur de la plateforme connecté")
    public Mono<PageReponse<AccesReponse>> mesDemandes(@RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return support.listerMesDemandes(PageDemandee.de(page, taille)).map(p -> p.map(AccesReponse::de));
    }

    public record DemandeRequete(
            @NotNull UUID institutionId,
            @NotBlank String motif,
            boolean notesAutorisees,
            boolean copiesAutorisees) {
    }

    public record AccesReponse(UUID id, UUID institutionId, String motif, String demandeurId, AccesSupport.Etat etat,
            Instant demandeLe, Instant expireLe, boolean notesAutorisees, boolean copiesAutorisees) {
        static AccesReponse de(AccesSupport a) {
            return new AccesReponse(a.id(), a.institutionId(), a.motif(), a.demandeurId(), a.etat(), a.demandeLe(),
                    a.expireLe(), a.notesAutorisees(), a.copiesAutorisees());
        }
    }
}
