package com.yowyob.teachingeducation.plateforme.adapter.out.kernel;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.kernel.NotificationKernelClient;
import com.yowyob.teachingeducation.plateforme.application.port.out.EnvoiNotificationsPort;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
class EnvoiNotificationsKernel implements EnvoiNotificationsPort {

    private final NotificationKernelClient notifications;
    private final ObjectMapper json;

    EnvoiNotificationsKernel(NotificationKernelClient notifications, ObjectMapper json) {
        this.notifications = notifications;
        this.json = json;
    }

    @Override
    public Mono<String> livrer(String destinataireId, ModeleNotification modele, String titre, String corps,
            Map<String, String> variables) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("template", modele.name());
        payload.put("recipientUserId", destinataireId);
        payload.put("title", titre);
        payload.put("body", corps);
        payload.put("variables", variables == null ? Map.of() : variables);
        payload.put("channels", new String[] {"IN_APP", "EMAIL"});
        return notifications.post("/deliveries", payload)
                .map(this::identifiant)
                .onErrorResume(e -> Mono.just(""));
    }

    @Override
    public Mono<String> ticketTempsReel(KernelAppel appel) {
        return notifications.post("/api/realtime/tickets", Map.of(), appel);
    }

    private String identifiant(String corps) {
        if (corps == null || corps.isBlank()) {
            return "";
        }
        try {
            JsonNode n = json.readTree(corps);
            for (String champ : new String[] {"id", "deliveryId", "uuid"}) {
                if (n.hasNonNull(champ)) {
                    return n.get(champ).asText();
                }
            }
        } catch (Exception ignored) {
            return corps.length() > 128 ? corps.substring(0, 128) : corps;
        }
        return "";
    }
}
