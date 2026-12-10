package com.yowyob.teachingeducation.evaluation.application.port.out;

import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Port de sortie pour l'accès aux inscriptions campus.
 * Fournit des méthodes de vérification d'inscription que le module M5 utilisera
 * pour restreindre les actions des formateurs et étudiants aux seules matières/classes
 * dont ils sont responsables.
 */
public interface InscriptionsCampusPort {

    /** Vérifie si un étudiant est inscrit à une version de programme donnée. */
    Mono<Boolean> estInscrit(String etudiantId, UUID programmeVersionId);

    /** Vérifie si un formateur enseigne une matière donnée. */
    Mono<Boolean> enseigne(String formateurId, UUID matiereId);

    /** Retourne la liste des étudiants inscrits à une version de programme. */
    Flux<String> etudiantsDe(UUID programmeVersionId);
}