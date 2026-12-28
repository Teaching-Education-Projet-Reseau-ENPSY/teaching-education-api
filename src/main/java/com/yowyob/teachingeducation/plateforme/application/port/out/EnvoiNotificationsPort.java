package com.yowyob.teachingeducation.plateforme.application.port.out;

import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import com.yowyob.teachingeducation.plateforme.domain.TicketTempsReel;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface EnvoiNotificationsPort {

    Mono<String> livrer(String destinataireId, ModeleNotification modele, String titre, String corps,
            Map<String, String> variables, boolean email);

    Mono<TicketTempsReel> ticketTempsReel(KernelAppel appel, UUID institutionId);
}
