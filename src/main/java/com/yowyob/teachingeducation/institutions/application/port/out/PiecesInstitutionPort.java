package com.yowyob.teachingeducation.institutions.application.port.out;

import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Validation et rattachement des pièces d'une institution via la façade fichiers de M9.
 */
public interface PiecesInstitutionPort {

    /**
     * Vérifie que la référence désigne un fichier déposé par le demandeur pour un usage pièce
     * d'institution et le rattache à {@code institutionId}. Retourne la référence Kernel validée.
     */
    Mono<String> verifierEtRattacher(String reference, UUID institutionId);
}
