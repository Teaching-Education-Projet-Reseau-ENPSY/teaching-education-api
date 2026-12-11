package com.yowyob.teachingeducation.vente.adapter.out.persistence;

import io.r2dbc.spi.Readable;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.r2dbc.core.DatabaseClient;

/** Conversions communes des adaptateurs R2DBC du module vente. */
final class Colonnes {

    private Colonnes() {
    }

    static Instant instant(Readable ligne, String colonne) {
        OffsetDateTime valeur = ligne.get(colonne, OffsetDateTime.class);
        return valeur == null ? null : valeur.toInstant();
    }

    /** Montant en francs CFA : numeric(14,0) en base, entier en Java. */
    static long montant(Readable ligne, String colonne) {
        BigDecimal valeur = ligne.get(colonne, BigDecimal.class);
        return valeur == null ? 0 : valeur.longValueExact();
    }

    static BigDecimal montant(long xaf) {
        return BigDecimal.valueOf(xaf);
    }

    static String joindre(Collection<UUID> ids) {
        return ids.stream().map(UUID::toString).sorted().collect(Collectors.joining(","));
    }

    static Set<UUID> separer(String texte) {
        if (texte == null || texte.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(texte.split(",")).map(String::trim).filter(s -> !s.isEmpty()).map(UUID::fromString)
                .collect(Collectors.toSet());
    }

    static DatabaseClient.GenericExecuteSpec lier(DatabaseClient.GenericExecuteSpec requete, String nom, Object valeur,
            Class<?> type) {
        return valeur == null ? requete.bindNull(nom, type) : requete.bind(nom, valeur);
    }
}
