package com.yowyob.teachingeducation.plateforme.adapter.out.kernel;

import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.kernel.NotificationKernelClient;
import com.yowyob.teachingeducation.plateforme.application.port.out.EnvoiNotificationsPort;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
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
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("template", modele.name());
        payload.put("recipientUserId", destinataireId);
        payload.put("title", titre);
        payload.put("body", corps);
        payload.put("variables", variables == null ? Map.of() : variables);
        payload.put("channels", email ? List.of("IN_APP", "EMAIL") : List.of("IN_APP"));
        return notifications.post("/deliveries", payload, Map.class, KernelAppel.application())
                .map(EnvoiNotificationsKernel::identifiant);
    }

    @Override
    public Mono<String> ticketTempsReel(KernelAppel appel, UUID institutionId) {
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("organizationId", institutionId.toString());
        corps.put("institutionId", institutionId.toString());
        return notifications.post("/api/realtime/tickets", corps, Map.class, appel)
                .map(m -> {
                    Object t = m.get("ticket");
                    if (t == null) {
                        t = m.get("id");
                    }
                    return t == null ? "" : String.valueOf(t);
                });
    }

    private static String identifiant(Map<?, ?> corps) {
        for (String champ : new String[] {"id", "deliveryId", "uuid"}) {
            Object v = corps.get(champ);
            if (v != null) {
                return String.valueOf(v);
            }
        }
        return "";
    }
}
