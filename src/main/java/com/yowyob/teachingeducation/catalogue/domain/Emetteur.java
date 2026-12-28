package com.yowyob.teachingeducation.catalogue.domain;

import java.time.Instant;
import java.util.UUID;

/** État courant d'une institution émettrice ; {@code depuis} nul si l'état est INCONNUE ou lu chez M3. */
public record Emetteur(UUID institutionId, EtatEmetteur etat, Instant depuis) {

    public static Emetteur inconnu(UUID institutionId) {
        return new Emetteur(institutionId, EtatEmetteur.INCONNUE, null);
    }
}
