package com.yowyob.teachingeducation.plateforme.adapter.out.kernel;

import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.kernel.NotificationKernelClient;
import com.yowyob.teachingeducation.plateforme.application.port.out.EnvoiNotificationsPort;
import com.yowyob.teachingeducation.plateforme.domain.CanalNotification;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import com.yowyob.teachingeducation.plateforme.domain.TicketTempsReel;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
class EnvoiNotificationsKernel implements EnvoiNotificationsPort {

    private final NotificationKernelClient notifications;

    EnvoiNotificationsKernel(NotificationKernelClient notifications) {
        this.notifications = notifications;
    }

    @Override
    public Mono<String> livrer(String destinataireId, ModeleNotification modele, String titre, String corps,
            Map<String, String> variables, CanalNotification canal) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("recipientUserId", destinataireId);
        payload.put("channel", canal.name());
        payload.put("templateCode", modele.name());
        payload.put("subject", titre);
        payload.put("body", corpsObligatoire(titre, corps));
        payload.put("variables", variables == null ? Map.of() : variables);
        return notifications.post("/deliveries", payload, Map.class, KernelAppel.application())
                .map(EnvoiNotificationsKernel::identifiant);
    }

    /**
     * Envoie un e-mail d'invitation vers une adresse brute.
     * Payload Kernel : {@code "recipientAddress"} remplace {@code "recipientUserId"},
     * canal fixé à {@code EMAIL}. Vérifié contre la spec openAPI Kernel v3
     * ({@code POST /api/notifications/deliveries}).
     *
     * <p>M9 ne persiste pas le lien ni le jeton d'invitation — les variables sont transmises
     * directement au moteur de template Kernel et ne sont jamais enregistrées en base.</p>
     */
    @Override
    public Mono<String> livrerParAdresse(String recipientAddress, ModeleNotification modele,
            String titre, String corps, Map<String, String> variables) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("recipientAddress", recipientAddress);
        payload.put("channel", "EMAIL");
        payload.put("templateCode", modele.name());
        payload.put("subject", titre);
        payload.put("body", corpsObligatoire(titre, corps));
        payload.put("variables", variables == null ? Map.of() : variables);
        return notifications.post("/deliveries", payload, Map.class, KernelAppel.application())
                .map(EnvoiNotificationsKernel::identifiant);
    }

    @Override
    public Mono<TicketTempsReel> ticketTempsReel(KernelAppel appel, String organisationKernelId) {
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("channels", List.of(organisationKernelId));
        return notifications.post("/api/realtime/tickets", corps, Map.class, appel)
                .map(EnvoiNotificationsKernel::ticketDepuis);
    }

    /** Le Kernel exige un {@code body} non vide. */
    static String corpsObligatoire(String titre, String corps) {
        if (corps != null && !corps.isBlank()) {
            return corps;
        }
        return titre == null ? "" : titre;
    }

    private static String identifiant(Map<?, ?> corps) {
        if (corps == null) {
            return "";
        }
        Object id = corps.get("id");
        return id == null ? "" : String.valueOf(id);
    }

    static TicketTempsReel ticketDepuis(Map<?, ?> corps) {
        if (corps == null) {
            throw new IllegalStateException("Le Kernel n'a pas renvoyé de ticket temps réel.");
        }
        Object url = corps.get("webSocketUrl");
        Object expire = corps.get("ticketExpiresAt");
        if (url == null || String.valueOf(url).isBlank() || expire == null || String.valueOf(expire).isBlank()) {
            throw new IllegalStateException("Le Kernel n'a pas renvoyé webSocketUrl et ticketExpiresAt.");
        }
        return new TicketTempsReel(String.valueOf(url), Instant.parse(String.valueOf(expire)));
    }
}
