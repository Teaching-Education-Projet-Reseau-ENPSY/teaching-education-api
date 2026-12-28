package com.yowyob.teachingeducation.catalogue.application.port.in;

import com.yowyob.teachingeducation.catalogue.domain.EtatVersion;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Versions datées d'une unité (TE-08-11). Une unité garde son identifiant d'une version du cours à la
 * suivante ; l'équipe du cours (auteur, co-formateur, administrateur du campus) joint à la version en
 * travail une note de version qui dit ce qui a changé.
 */
public interface HistoriqueUniteUseCase {

    int NOTE_MAX = 500;

    /** Note de la version en travail (brouillon ou refusée) ; 422 VERSION_NON_MODIFIABLE sinon. */
    Mono<EntreeHistorique> noter(UUID coursId, UUID uniteId, String note);

    /** Une entrée par version du cours qui contient l'unité, la plus ancienne d'abord. */
    Mono<List<EntreeHistorique>> historique(UUID coursId, UUID uniteId);

    /**
     * @param modifiee l'unité diffère de la version précédente qui la contenait (vrai pour la première)
     * @param note     note de version, nulle si aucune
     */
    record EntreeHistorique(int version, EtatVersion etat, Instant creeeLe, Instant publieeLe, boolean modifiee,
            String note, String notePar, Instant noteLe) {
    }
}
