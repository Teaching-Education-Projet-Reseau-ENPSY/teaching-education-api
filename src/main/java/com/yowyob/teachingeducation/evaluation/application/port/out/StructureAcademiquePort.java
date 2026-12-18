package com.yowyob.teachingeducation.evaluation.application.port.out;

import com.yowyob.teachingeducation.evaluation.domain.StructureSemestre;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Port de lecture de la structure académique publiée par le module campus (M4) et de clôture du
 * semestre, filtré par institution.
 */
public interface StructureAcademiquePort {

    Mono<StructureSemestre> trouverSemestre(UUID programmeVersionId, UUID semestreId, UUID institutionId);

    Mono<StructureSemestre> trouverSemestreParId(UUID semestreId, UUID institutionId);

    Mono<StructureSemestre> cloturerSemestre(UUID semestreId, UUID institutionId);
}
