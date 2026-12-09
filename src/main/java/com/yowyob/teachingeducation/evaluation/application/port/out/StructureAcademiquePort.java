package com.yowyob.teachingeducation.evaluation.application.port.out;

import com.yowyob.teachingeducation.evaluation.domain.StructureSemestre;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Port vers la structure académique d'un semestre (UE, matières, crédits, coefficients, clôture),
 * filtré par institution.
 */
public interface StructureAcademiquePort {

    Mono<StructureSemestre> enregistrer(StructureSemestre structure);

    Mono<StructureSemestre> trouverSemestre(UUID programmeVersionId, UUID semestreId, UUID institutionId);

    Mono<StructureSemestre> trouverSemestreParId(UUID semestreId, UUID institutionId);
}
