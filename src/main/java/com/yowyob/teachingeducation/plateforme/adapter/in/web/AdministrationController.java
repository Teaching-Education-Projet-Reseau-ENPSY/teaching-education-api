package com.yowyob.teachingeducation.plateforme.adapter.in.web;

import com.yowyob.teachingeducation.plateforme.application.port.in.AdministrerPlateformeUseCase;
import com.yowyob.teachingeducation.plateforme.domain.ActionJournal;
import com.yowyob.teachingeducation.plateforme.domain.CleParametre;
import com.yowyob.teachingeducation.plateforme.domain.EtatEnvoi;
import com.yowyob.teachingeducation.plateforme.domain.FiltreJournal;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import com.yowyob.teachingeducation.plateforme.domain.NotificationMetier;
import com.yowyob.teachingeducation.plateforme.domain.ParametrePlateforme;
import com.yowyob.teachingeducation.plateforme.domain.Suspension;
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
import org.springframework.http.server.reactive.ServerHttpRequest;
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
    @Operation(summary = "Suspendre un utilisateur (CU51)")
    public Mono<SuspensionReponse> suspendre(@Valid @RequestBody SuspendreRequete requete, ServerHttpRequest http) {
        return admin.suspendre(requete.utilisateurId(), requete.motif(), Adresses.ip(http)).map(SuspensionReponse::de);
    }

    @PostMapping("/suspensions/{suspensionId}/levee")
    public Mono<SuspensionReponse> lever(@PathVariable UUID suspensionId, ServerHttpRequest http) {
        return admin.leverSuspension(suspensionId, Adresses.ip(http)).map(SuspensionReponse::de);
    }

    @GetMapping("/suspensions")
    public Mono<PageReponse<SuspensionReponse>> listerSuspensions(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille,
            @RequestParam(required = false, defaultValue = "true") boolean activesSeulement) {
        return admin.listerSuspensions(PageDemandee.de(page, taille), activesSeulement)
                .map(p -> p.map(SuspensionReponse::de));
    }

    @PutMapping("/parametres/{cle}")
    public Mono<ParametreReponse> parametre(@PathVariable CleParametre cle, @Valid @RequestBody ParametreRequete requete,
            ServerHttpRequest http) {
        return admin.enregistrerParametre(cle, requete.valeur(), requete.effetLe(), Adresses.ip(http))
                .map(ParametreReponse::de);
    }

    @GetMapping("/parametres")
    public Mono<PageReponse<ParametreReponse>> parametres(@RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return admin.listerParametres(PageDemandee.de(page, taille)).map(p -> p.map(ParametreReponse::de));
    }

    @GetMapping("/journal")
    public Mono<PageReponse<JournalReponse>> journal(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille,
            @RequestParam(required = false) String acteurId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String cibleId,
            @RequestParam(required = false) Instant depuis,
            @RequestParam(required = false) Instant jusqua) {
        FiltreJournal filtre = new FiltreJournal(acteurId, action, cibleId, depuis, jusqua);
        return admin.journal(filtre, PageDemandee.de(page, taille)).map(p -> p.map(JournalReponse::de));
    }

    @GetMapping("/notifications-echec")
    public Mono<PageReponse<EchecNotificationReponse>> echecs(@RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return admin.notificationsEnEchec(PageDemandee.de(page, taille)).map(p -> p.map(EchecNotificationReponse::de));
    }

    public record SuspendreRequete(
            @NotBlank @Size(max = 64) String utilisateurId,
            @NotBlank(message = "Le motif de suspension est obligatoire.") @Size(max = Suspension.MOTIF_MAX) String motif) {
    }

    public record ParametreRequete(@NotNull String valeur, Instant effetLe) {
    }

    public record SuspensionReponse(UUID id, String utilisateurId, String motif, String auteurId, Instant debut,
            Instant fin, boolean active) {
        static SuspensionReponse de(Suspension s) {
            return new SuspensionReponse(s.id(), s.utilisateurId(), s.motif(), s.auteurId(), s.debut(), s.fin(),
                    s.estActive());
        }
    }

    public record ParametreReponse(UUID id, CleParametre cle, String valeur, Instant effetLe, String auteurId) {
        static ParametreReponse de(ParametrePlateforme p) {
            return new ParametreReponse(p.id(), p.cle(), p.valeur(), p.effetLe(), p.auteurId());
        }
    }

    public record JournalReponse(UUID id, String acteurId, String action, String cibleId, String detail,
            String adresseIp, Instant creeLe) {
        static JournalReponse de(ActionJournal a) {
            return new JournalReponse(a.id(), a.acteurId(), a.action(), a.cibleId(), a.detail(), a.adresseIp(),
                    a.creeLe());
        }
    }

    public record EchecNotificationReponse(UUID id, String destinataireId, ModeleNotification modele, EtatEnvoi etat,
            String erreur, int tentatives) {
        static EchecNotificationReponse de(NotificationMetier n) {
            return new EchecNotificationReponse(n.id(), n.destinataireId(), n.modele(), n.etat(), n.erreur(),
                    n.tentatives());
        }
    }
}
