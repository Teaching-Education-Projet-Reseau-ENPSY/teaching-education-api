package com.yowyob.teachingeducation.plateforme.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Lien de lecture FILE. Le Kernel fixe seul la validité de l'URL ; {@code expireLe} est une
 * indication locale. RNF-07 (15 min au plus) reste à confirmer auprès de Yowyob.
 */
public record LienSigne(UUID fichierId, String url, Instant expireLe) {

    public static final Duration DUREE_MAX = Duration.ofMinutes(15);

    public LienSigne {
        if (fichierId == null || url == null || url.isBlank() || expireLe == null) {
            throw new IllegalArgumentException("Fichier, URL et expiration sont obligatoires.");
        }
    }

    public static LienSigne de(UUID fichierId, String url, Duration duree) {
        Duration retenue = duree == null || duree.compareTo(DUREE_MAX) > 0 || duree.isNegative() || duree.isZero()
                ? DUREE_MAX
                : duree;
        return new LienSigne(fichierId, url, Instant.now().plus(retenue));
    }
}
