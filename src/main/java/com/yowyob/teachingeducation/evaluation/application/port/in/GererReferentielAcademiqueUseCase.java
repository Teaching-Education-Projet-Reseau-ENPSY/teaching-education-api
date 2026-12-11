package com.yowyob.teachingeducation.evaluation.application.port.in;

import com.yowyob.teachingeducation.evaluation.domain.StructureSemestre;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Clôture d'un semestre pour l'édition des bulletins et la prise en compte des absences.
 */
public interface GererReferentielAcademiqueUseCase {

    Mono<StructureSemestre> cloturerSemestre(UUID semestreId);
}
