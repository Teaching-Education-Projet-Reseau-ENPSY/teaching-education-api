package com.yowyob.teachingeducation.plateforme.adapter.out.kernel;

import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.kernel.NotificationKernelClient;
import com.yowyob.teachingeducation.plateforme.application.port.out.EnvoiNotificationsPort;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import com.yowyob.teachingeducation.plateforme.domain.TicketTempsReel;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
            Map<String, String> variables, boolean email) {
        Mono<String> inApp = livrerCanal(destinataireId, modele, titre, corps, variables, "IN_APP");
        if (!email) {
            return inApp;
        }
        return inApp.flatMap(id -> livrerCanal(destinataireId, modele, titre, corps, variables, "EMAIL").thenReturn(id));
    }

    @Override
    public Mono<TicketTempsReel> ticketTempsReel(KernelAppel appel, UUID institutionId) {
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("channels", List.of(institutionId.toString()));
        return notifications.post("/api/realtime/tickets", corps, Map.class, appel)
                .map(EnvoiNotificationsKernel::ticketDepuis);
    }

    private Mono<String> livrerCanal(String destinataireId, ModeleNotification modele, String titre, String corps,
            Map<String, String> variables, String canal) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("recipientUserId", destinataireId);
        payload.put("channel", canal);
        payload.put("templateCode", modele.name());
        payload.put("subject", titre);
        payload.put("body", corpsObligatoire(titre, corps));
        payload.put("variables", variables == null ? Map.of() : variables);
        return notifications.post("/deliveries", payload, Map.class, KernelAppel.application())
                .map(EnvoiNotificationsKernel::identifiant);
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
