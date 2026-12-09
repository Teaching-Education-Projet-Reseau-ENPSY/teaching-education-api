package com.yowyob.teachingeducation.plateforme.adapter.in.web;

import com.yowyob.teachingeducation.plateforme.application.port.in.AdministrerPlateformeUseCase;
import com.yowyob.teachingeducation.plateforme.domain.ActionJournal;
import com.yowyob.teachingeducation.plateforme.domain.ParametrePlateforme;
import com.yowyob.teachingeducation.plateforme.domain.Suspension;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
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
@RequestMapping("/api/plateforme/admin")
@Tag(name = "Plateforme — administration", description = "RF-ADM-01 : suspensions, paramètres, journal")
public class AdministrationController {

    private final AdministrerPlateformeUseCase admin;

    public AdministrationController(AdministrerPlateformeUseCase admin) {
        this.admin = admin;
    }

    @PostMapping("/suspensions")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Suspendre un utilisateur")
    public Mono<SuspensionReponse> suspendre(@Valid @RequestBody SuspendreRequete requete) {
        return admin.suspendre(requete.utilisateurId(), requete.motif()).map(SuspensionReponse::de);
    }

    @PostMapping("/suspensions/{suspensionId}/levee")
    @Operation(summary = "Lever une suspension")
    public Mono<SuspensionReponse> lever(@PathVariable UUID suspensionId) {
        return admin.leverSuspension(suspensionId).map(SuspensionReponse::de);
    }

    @GetMapping("/suspensions")
    @Operation(summary = "Lister les suspensions")
    public Mono<PageReponse<SuspensionReponse>> listerSuspensions(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille,
            @RequestParam(required = false, defaultValue = "true") boolean activesSeulement) {
        return admin.listerSuspensions(PageDemandee.de(page, taille), activesSeulement)
                .map(p -> p.map(SuspensionReponse::de));
    }

    @PutMapping("/parametres/{cle}")
    @Operation(summary = "Enregistrer un paramètre de plateforme")
    public Mono<ParametreReponse> parametre(@PathVariable String cle, @Valid @RequestBody ParametreRequete requete) {
        return admin.enregistrerParametre(cle, requete.valeur()).map(ParametreReponse::de);
    }

    @GetMapping("/parametres")
    @Operation(summary = "Lister les paramètres")
    public Mono<PageReponse<ParametreReponse>> parametres(@RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return admin.listerParametres(PageDemandee.de(page, taille)).map(p -> p.map(ParametreReponse::de));
    }

    @GetMapping("/journal")
    @Operation(summary = "Journal des actions d'administration")
    public Mono<PageReponse<JournalReponse>> journal(@RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return admin.journal(PageDemandee.de(page, taille)).map(p -> p.map(JournalReponse::de));
    }

    public record SuspendreRequete(
            @NotBlank @Size(max = 64) String utilisateurId,
            @NotBlank @Size(max = Suspension.MOTIF_MAX) String motif) {
    }

    public record ParametreRequete(@Size(max = ParametrePlateforme.VALEUR_MAX) String valeur) {
    }

    public record SuspensionReponse(UUID id, String utilisateurId, String motif, String auteurId, Instant debut,
            Instant fin, boolean active) {
        static SuspensionReponse de(Suspension s) {
            return new SuspensionReponse(s.id(), s.utilisateurId(), s.motif(), s.auteurId(), s.debut(), s.fin(),
                    s.estActive());
        }
    }

    public record ParametreReponse(String cle, String valeur, Instant modifieLe) {
        static ParametreReponse de(ParametrePlateforme p) {
            return new ParametreReponse(p.cle(), p.valeur(), p.modifieLe());
        }
    }

    public record JournalReponse(UUID id, String acteurId, String action, String cibleId, String detail, Instant creeLe) {
        static JournalReponse de(ActionJournal a) {
            return new JournalReponse(a.id(), a.acteurId(), a.action(), a.cibleId(), a.detail(), a.creeLe());
        }
    }
}
