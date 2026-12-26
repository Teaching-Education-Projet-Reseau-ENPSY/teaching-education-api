package com.yowyob.teachingeducation.acces.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Une ligne du registre. Jamais modifiée ni effacée : une correction est une écriture inverse
 * ({@code inverseDe} désigne alors l'écriture corrigée).
 *
 * @param ligne rang dans l'événement comptable, à partir de 1
 */
public record Ecriture(UUID id, String evenementCle, int ligne, String compte, Sens sens, long montantXaf,
        Instant creeLe, UUID inverseDe) {

    public Ecriture {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(sens, "sens");
        Objects.requireNonNull(creeLe, "creeLe");
        if (evenementCle == null || evenementCle.isBlank() || compte == null || compte.isBlank()) {
            throw new IllegalArgumentException("La clé d'événement et le compte sont obligatoires");
        }
        if (ligne < 1) {
            throw new IllegalArgumentException("Le rang d'une ligne commence à 1");
        }
        if (montantXaf <= 0) {
            throw new IllegalArgumentException("Le montant d'une écriture est strictement positif");
        }
    }

    /** Montant signé : positif au crédit, négatif au débit. */
    public long montantSigne() {
        return sens == Sens.CREDIT ? montantXaf : -montantXaf;
    }
}
