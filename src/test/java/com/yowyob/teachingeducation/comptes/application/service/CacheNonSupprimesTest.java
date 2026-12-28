package com.yowyob.teachingeducation.comptes.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/** Revue M1 sur la PR #23 : le cache ne doit pas garder ses entrées expirées pour toujours. */
class CacheNonSupprimesTest {

    private static final Instant T0 = Instant.parse("2026-12-27T10:00:00Z");
    private static final Duration TRENTE_SECONDES = Duration.ofSeconds(30);

    private final AtomicReference<Instant> maintenant = new AtomicReference<>(T0);

    private CacheNonSupprimes cache(int limite) {
        return new CacheNonSupprimes(TRENTE_SECONDES, limite, maintenant::get);
    }

    @Test
    void uneEntreeValablePuisExpireeEstRetireeALaRelecture() {
        CacheNonSupprimes cache = cache(100);
        cache.retenir("u1");
        maintenant.set(T0.plusSeconds(29));
        assertThat(cache.contient("u1")).isTrue();

        maintenant.set(T0.plusSeconds(30));
        assertThat(cache.contient("u1")).isFalse();
        assertThat(cache.taille()).isZero();
    }

    @Test
    void pleinIlRetireDAbordLesEntreesExpirees() {
        CacheNonSupprimes cache = cache(3);
        cache.retenir("ancien-1");
        cache.retenir("ancien-2");
        maintenant.set(T0.plusSeconds(20));
        cache.retenir("recent");
        maintenant.set(T0.plusSeconds(40)); // les deux anciens ont expiré, pas « recent »

        cache.retenir("nouveau");

        assertThat(cache.taille()).isEqualTo(2);
        assertThat(cache.contient("recent")).isTrue();
        assertThat(cache.contient("nouveau")).isTrue();
    }

    @Test
    void pleinDEntreesValablesIlSeVidePlutotQueDeGrossir() {
        CacheNonSupprimes cache = cache(3);
        for (int i = 0; i < 10; i++) {
            cache.retenir("u" + i);
            assertThat(cache.taille()).isLessThanOrEqualTo(3);
        }
        assertThat(cache.contient("u9")).isTrue();
    }

    @Test
    void oublierRetireLEntree() {
        CacheNonSupprimes cache = cache(100);
        cache.retenir("u1");
        cache.oublier("u1");
        assertThat(cache.contient("u1")).isFalse();
    }
}
