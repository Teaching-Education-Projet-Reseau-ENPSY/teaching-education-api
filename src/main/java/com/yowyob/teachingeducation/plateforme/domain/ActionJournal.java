package com.yowyob.teachingeducation.plateforme.domain;

import java.time.Instant;
import java.util.UUID;

/** Journal local des actions d'administration (ajout seul). */
public record ActionJournal(UUID id, String acteurId, String action, String cibleId, String detail, Instant creeLe) {

    public static final int ACTION_MAX = 80;
    public static final int DETAIL_MAX = 2000;

    public ActionJournal {
        if (id == null || acteurId == null || action == null || action.isBlank() || creeLe == null) {
            throw new IllegalArgumentException("Acteur, action et date sont obligatoires.");
        }
        if (action.length() > ACTION_MAX) {
            throw new IllegalArgumentException("Action trop longue.");
        }
        if (detail != null && detail.length() > DETAIL_MAX) {
            throw new IllegalArgumentException("Détail trop long.");
        }
    }

    public static ActionJournal de(String acteurId, String action, String cibleId, String detail) {
        return new ActionJournal(UUID.randomUUID(), acteurId, action, cibleId, detail == null ? "" : detail,
                Instant.now());
    }
}
