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
     * Ticket temps réel pour le canal de l'organisation Kernel de l'institution
     * ({@code organisationKernelId}), pas l'UUID local.
     */
    Mono<TicketTempsReel> ticketTempsReel(KernelAppel appel, String organisationKernelId);
}
