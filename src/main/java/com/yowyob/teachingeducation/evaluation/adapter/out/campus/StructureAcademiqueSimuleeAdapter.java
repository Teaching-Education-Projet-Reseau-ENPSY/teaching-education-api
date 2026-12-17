package com.yowyob.teachingeducation.evaluation.adapter.out.campus;

import com.yowyob.teachingeducation.evaluation.application.port.out.StructureAcademiquePort;
import com.yowyob.teachingeducation.evaluation.domain.StructureSemestre;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Implémentation simulée du port de lecture de la structure académique publiée par M4.
 */
@Component
public class StructureAcademiqueSimuleeAdapter implements StructureAcademiquePort {

    private final Map<String, StructureSemestre> semestres = new ConcurrentHashMap<>();

    public void publierStructure(StructureSemestre structure) {
        semestres.put(cle(structure.institutionId(), structure.semestreId()), structure);
    }

    public void reinitialiser() {
        semestres.clear();
    }

    @Override
    public Mono<StructureSemestre> trouverSemestre(UUID programmeVersionId, UUID semestreId, UUID institutionId) {
        return Mono.justOrEmpty(semestres.get(cle(institutionId, semestreId)))
                .filter(s -> s.programmeVersionId().equals(programmeVersionId));
    }

    @Override
    public Mono<StructureSemestre> trouverSemestreParId(UUID semestreId, UUID institutionId) {
        return Mono.justOrEmpty(semestres.get(cle(institutionId, semestreId)));
    }

    @Override
    public Mono<StructureSemestre> cloturerSemestre(UUID semestreId, UUID institutionId) {
        StructureSemestre existant = semestres.get(cle(institutionId, semestreId));
        if (existant == null) {
            return Mono.empty();
        }
        if (existant.cloture()) {
            return Mono.just(existant);
        }
        StructureSemestre cloture = new StructureSemestre(
                existant.institutionId(), existant.programmeVersionId(), existant.semestreId(),
                existant.libelle(), true, Instant.now(), existant.ues());
        semestres.put(cle(institutionId, semestreId), cloture);
        return Mono.just(cloture);
    }

    private static String cle(UUID institutionId, UUID semestreId) {
        return institutionId + ":" + semestreId;
    }
}
