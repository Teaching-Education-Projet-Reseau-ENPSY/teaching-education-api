package com.yowyob.teachingeducation.evaluation.application.port.in;

import com.yowyob.teachingeducation.evaluation.domain.StructureSemestre;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Synchronisation de la structure académique d'un semestre (port d'entrée utilisé par le module
 * campus M4 ou par l'administration du campus).
 */
public interface GererReferentielAcademiqueUseCase {

    Mono<StructureSemestre> synchroniserSemestre(SynchroniserSemestreCommande commande);

    Mono<StructureSemestre> cloturerSemestre(UUID semestreId);

    record SynchroniserSemestreCommande(
            UUID programmeVersionId,
            UUID semestreId,
            String libelle,
            boolean cloture,
            List<UeCommande> ues) {
    }

    record UeCommande(
            UUID ueId,
            String code,
            String libelle,
            int credits,
            List<MatiereCommande> matieres) {
    }

    record MatiereCommande(
            UUID matiereId,
            String code,
            String libelle,
            BigDecimal coefficient) {
    }
}
