package com.yowyob.teachingeducation.acces.adapter.out.provisoire;

import com.yowyob.teachingeducation.acces.application.port.out.CoursDuProgrammePort;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * PROVISOIRE, à remplacer avec M4. Échoue volontairement : l'événement d'inscription est ainsi
 * représenté puis gardé en échec (relançable), au lieu d'être marqué traité sans créer de droit.
 */
@Component
class CoursDuProgrammeProvisoire implements CoursDuProgrammePort {

    @Override
    public Mono<List<String>> coursDe(UUID institutionId, UUID programmeVersionId) {
        return Mono.error(new IllegalStateException("Liste des cours d'un programme pas encore fournie (M4)."));
    }
}
