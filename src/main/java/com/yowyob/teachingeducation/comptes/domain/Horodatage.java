package com.yowyob.teachingeducation.comptes.domain;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Date courante tronquée à la microseconde : PostgreSQL ne garde pas les nanosecondes, la date
 * rendue au client est donc exactement celle qui sera relue plus tard.
 */
public final class Horodatage {

    private Horodatage() {
    }

    public static Instant maintenant() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
