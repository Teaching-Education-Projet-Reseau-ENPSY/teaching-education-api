package com.yowyob.teachingeducation.plateforme.application.port.out;

import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.plateforme.domain.CanalNotification;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import com.yowyob.teachingeducation.plateforme.domain.TicketTempsReel;
import java.util.Map;
import reactor.core.publisher.Mono;

public interface EnvoiNotificationsPort {

    /** Livre un seul canal Kernel. Une relance ne rappelle que les canaux encore en échec. */
    Mono<String> livrer(String destinataireId, ModeleNotification modele, String titre, String corps,
            Map<String, String> variables, CanalNotification canal);

    /**
     * Envoie un e-mail d'invitation à une adresse brute ({@code recipientAddress}) pour une
     * personne qui n'a pas encore de compte Yowyob.
     *
     * <p>Payload Kernel : {@code POST /api/notifications/deliveries} avec
     * {@code "channel":"EMAIL"} et {@code "recipientAddress"} à la place de
     * {@code "recipientUserId"}. Vérifié contre la spec openAPI Kernel v3.</p>
     *
     * @param recipientAddress adresse e-mail brute du destinataire
     * @param modele           modèle de notification (ex. {@code INVITATION_MEMBRE})
     * @param titre            sujet de l'e-mail ({@code subject})
     * @param corps            corps de l'e-mail ({@code body}, obligatoire côté Kernel)
     * @param variables        variables de personnalisation passées au moteur de template ;
     *                         ne jamais inclure de jeton brut — les passer dans les variables
     *                         pour que le moteur de template les insère côté rendu
     * @return l'identifiant de livraison Kernel ({@code deliveryId})
     */
    Mono<String> livrerParAdresse(String recipientAddress, ModeleNotification modele,
            String titre, String corps, Map<String, String> variables);

    /**
     * Ticket temps réel pour le canal de l'organisation Kernel de l'institution
     * ({@code organisationKernelId}), pas l'UUID local.
     */
    Mono<TicketTempsReel> ticketTempsReel(KernelAppel appel, String organisationKernelId);
}
