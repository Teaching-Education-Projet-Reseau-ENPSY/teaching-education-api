package com.yowyob.teachingeducation.vente.application.service;

import java.time.Clock;
import java.time.Instant;

/** Horloge du module (remplaçable dans les tests pour simuler les délais de 15 minutes et 24 heures). */
public record HorlogeVente(Clock clock) {

    public Instant maintenant() {
        return Instant.now(clock);
    }
}
