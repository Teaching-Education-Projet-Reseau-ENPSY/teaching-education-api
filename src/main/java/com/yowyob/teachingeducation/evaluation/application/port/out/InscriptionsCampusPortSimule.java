package com.yowyob.teachingeducation.evaluation.application.port.out;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Implémentation simulée du port InscriptionsCampusPort.
 * Utilise des données en mémoire pour le développement et les tests avant que le module M4
 * ne fournisse son implémentation réelle via sa PR #1.
 */
public class InscriptionsCampusPortSimule implements InscriptionsCampusPort {

    private final Map<String, UUID> etudiantParProgrammeId = new HashMap<>();
    private final Map<UUID, List<String>> inversEtdParProgrammeId = new HashMap<>();
    private final Map<String, UUID> formateurParMatiereId = new HashMap<>();
    private final Map<UUID, List<String>> matieresEnseigneesParFormateurId = new HashMap<>();

    @Override
    public Mono<Boolean> estInscrit(String etudiantId, UUID programmeVersionId) {
        UUID programmeStocke = etudiantParProgrammeId.get(etudiantId);
        return Mono.just(programmeStocke != null && programmeStocke.equals(programmeVersionId));
    }

    @Override
    public Mono<Boolean> enseigne(String formateurId, UUID matiereId) {
        UUID matiereStocke = formateurParMatiereId.get(formateurId);
        return Mono.just(matiereStocke != null && matiereStocke.equals(matiereId));
    }

    @Override
    public Flux<String> etudiantsDe(UUID programmeVersionId) {
        List<String> etudiants = inversEtdParProgrammeId.get(programmeVersionId);
        if (etudiants == null) {
            return Flux.empty();
        }
        return Flux.fromIterable(etudiants);
    }

    /** Ajoute un étudiant à une version de programme (côté administration). */
    public void ajouterInscription(String etudiantId, UUID programmeVersionId) {
        etudiantParProgrammeId.put(etudiantId, programmeVersionId);
        List<String> list = inversEtdParProgrammeId.get(programmeVersionId);
        if (list == null) {
            list = new ArrayList<>();
            inversEtdParProgrammeId.put(programmeVersionId, list);
        }
        list.add(etudiantId);
    }

    /** Ajoute un formateur à une matière (côté administration). */
    public void ajouterEnseignement(String formateurId, UUID matiereId) {
        formateurParMatiereId.put(formateurId, matiereId);
        List<String> list = matieresEnseigneesParFormateurId.get(matiereId);
        if (list == null) {
            list = new ArrayList<>();
            matieresEnseigneesParFormateurId.put(matiereId, list);
        }
        list.add(formateurId);
    }
}