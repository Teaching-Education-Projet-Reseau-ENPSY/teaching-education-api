package com.yowyob.teachingeducation.acces.adapter.out.securite;

import com.yowyob.teachingeducation.acces.application.port.out.CompteActifPort;
import com.yowyob.teachingeducation.shared.securite.ConsultationSuspensionsPort;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Un compte est actif s'il n'a pas de suspension en cours. */
@Component
class CompteActifSuspensionsAdapter implements CompteActifPort {

    private final ConsultationSuspensionsPort suspensions;

    CompteActifSuspensionsAdapter(ConsultationSuspensionsPort suspensions) {
        this.suspensions = suspensions;
    }

    @Override
    public Mono<Boolean> estActif(String utilisateurId) {
        return suspensions.estActivementSuspendu(utilisateurId).map(suspendu -> !suspendu);
    }
}
