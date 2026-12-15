package com.yowyob.teachingeducation.plateforme.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

public record AccesSupport(UUID id, UUID institutionId, String motif, String demandeurId, Etat etat,
        Instant demandeLe, Instant decideLe, String decideurId, Instant expireLe, boolean notesAutorisees,
        boolean copiesAutorisees) {

    public static final Duration DUREE_MAX = Duration.ofHours(24);

    public enum Etat {
        DEMANDE,
        ACCEPTE,
        REFUSE,
        EXPIRE,
        FERME
    }

    public AccesSupport {
        if (id == null || institutionId == null || motif == null || motif.isBlank() || demandeurId == null
                || etat == null || demandeLe == null) {
            throw new IllegalArgumentException("Institution, motif, demandeur et date sont obligatoires.");
        }
    }

    public static AccesSupport demander(UUID institutionId, String motif, String demandeurId, boolean notes,
            boolean copies) {
        return new AccesSupport(UUID.randomUUID(), institutionId, motif.trim(), demandeurId, Etat.DEMANDE,
                Instant.now(), null, null, null, notes, copies);
    }

    public AccesSupport accepter(String decideurId) {
        Instant maintenant = Instant.now();
        return new AccesSupport(id, institutionId, motif, demandeurId, Etat.ACCEPTE, demandeLe, maintenant,
                decideurId, maintenant.plus(DUREE_MAX), notesAutorisees, copiesAutorisees);
    }

    public AccesSupport refuser(String decideurId) {
        return new AccesSupport(id, institutionId, motif, demandeurId, Etat.REFUSE, demandeLe, Instant.now(),
                decideurId, null, notesAutorisees, copiesAutorisees);
    }

    public AccesSupport expirer() {
        return new AccesSupport(id, institutionId, motif, demandeurId, Etat.EXPIRE, demandeLe, decideLe, decideurId,
                expireLe, notesAutorisees, copiesAutorisees);
    }

    public AccesSupport fermer() {
        return new AccesSupport(id, institutionId, motif, demandeurId, Etat.FERME, demandeLe, Instant.now(),
                decideurId, expireLe, notesAutorisees, copiesAutorisees);
    }

    public boolean estActif(Instant maintenant) {
        return etat == Etat.ACCEPTE && expireLe != null && maintenant.isBefore(expireLe);
    }
}
