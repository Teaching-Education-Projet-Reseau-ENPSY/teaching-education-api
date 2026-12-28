package com.yowyob.teachingeducation.plateforme.adapter.in.web;

import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import com.yowyob.teachingeducation.plateforme.domain.NotificationMetier;
import com.yowyob.teachingeducation.plateforme.domain.TicketTempsReel;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import com.yowyob.teachingeducation.plateforme.domain.EtatEnvoi;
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
@RequestMapping("/api/plateforme/notifications")
@Tag(name = "Plateforme — notifications", description = "Façade NOTIFICATION : envoi, boîte, temps réel")
public class NotificationController {

    private final NotifierUseCase notifications;

    public NotificationController(NotifierUseCase notifications) {
        this.notifications = notifications;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Envoyer une notification métier (modules et administration)")
    public Mono<NotificationReponse> envoyer(@Valid @RequestBody EnvoyerNotificationRequete requete) {
        return notifications.envoyerParAdministration(new NotifierUseCase.EnvoyerNotificationCommande(
                requete.destinataireId(), requete.institutionId(), requete.modele(), requete.titre(),
                requete.corps() == null ? "" : requete.corps(), requete.variables()))
                .map(NotificationReponse::de);
    }

    @GetMapping
    @Operation(summary = "Boîte de réception de l'utilisateur connecté")
    public Mono<PageReponse<NotificationReponse>> boite(@RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return notifications.boite(PageDemandee.de(page, taille)).map(p -> p.map(NotificationReponse::de));
    }

    @PostMapping("/{notificationId}/lecture")
    @Operation(summary = "Marquer une notification comme lue")
    public Mono<NotificationReponse> marquerLue(@PathVariable UUID notificationId) {
        return notifications.marquerLue(notificationId).map(NotificationReponse::de);
    }

    @PostMapping("/ticket-temps-reel")
    @Operation(summary = "Ticket temps réel pour le canal de l'organisation Kernel de l'institution")
    public Mono<TicketReponse> ticket() {
        return notifications.ticketTempsReel().map(TicketReponse::de);
    }

    @GetMapping("/preferences")
    public Mono<java.util.List<PreferenceReponse>> preferences() {
        return notifications.preferences().map(p -> new PreferenceReponse(p.modele(), p.emailActif())).collectList();
    }

    @PutMapping("/preferences/{modele}")
    public Mono<Void> preference(@PathVariable ModeleNotification modele, @RequestBody PreferenceRequete requete) {
        return notifications.enregistrerPreference(modele, requete.emailActif());
    }

    public record EnvoyerNotificationRequete(
            @NotBlank String destinataireId,
            UUID institutionId,
            @NotNull ModeleNotification modele,
            @NotBlank @Size(max = NotificationMetier.TITRE_MAX) String titre,
            @Size(max = NotificationMetier.CORPS_MAX) String corps,
            Map<String, String> variables) {
    }

    public record NotificationReponse(UUID id, String destinataireId, UUID institutionId, ModeleNotification modele,
            String titre, String corps, boolean lue, Instant creeLe, EtatEnvoi etat, String erreur) {
        static NotificationReponse de(NotificationMetier n) {
            return new NotificationReponse(n.id(), n.destinataireId(), n.institutionId(), n.modele(), n.titre(),
                    n.corps(), n.lue(), n.creeLe(), n.etat(), n.erreur());
        }
    }

    public record TicketReponse(String webSocketUrl, Instant ticketExpiresAt) {
        static TicketReponse de(TicketTempsReel ticket) {
            return new TicketReponse(ticket.webSocketUrl(), ticket.ticketExpiresAt());
        }
    }

    public record PreferenceRequete(boolean emailActif) {
    }

    public record PreferenceReponse(ModeleNotification modele, boolean emailActif) {
    }
}
