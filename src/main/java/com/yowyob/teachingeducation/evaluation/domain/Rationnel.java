package com.yowyob.teachingeducation.evaluation.domain;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Nombre rationnel exact utilisé pour les calculs intermédiaires de moyennes (modèle mathématique,
 * chapitre 1 et chapitre 6), évitant toute erreur d'arrondi en virgule flottante.
 */
public final class Rationnel implements Comparable<Rationnel> {

    public static final Rationnel ZERO = new Rationnel(BigInteger.ZERO, BigInteger.ONE);

    private final BigInteger numerateur;
    private final BigInteger denominateur;

    private Rationnel(BigInteger numerateur, BigInteger denominateur) {
        if (denominateur.signum() == 0) {
            throw new IllegalArgumentException("Le dénominateur d'un rationnel ne peut pas être nul.");
        }
        if (denominateur.signum() < 0) {
            numerateur = numerateur.negate();
            denominateur = denominateur.negate();
        }
        if (numerateur.signum() == 0) {
            this.numerateur = BigInteger.ZERO;
            this.denominateur = BigInteger.ONE;
        } else {
            BigInteger pgcd = numerateur.abs().gcd(denominateur);
            this.numerateur = numerateur.divide(pgcd);
            this.denominateur = denominateur.divide(pgcd);
        }
    }

    public static Rationnel de(BigDecimal valeur) {
        Objects.requireNonNull(valeur, "La valeur décimale est obligatoire.");
        if (valeur.scale() <= 0) {
            return new Rationnel(valeur.toBigIntegerExact(), BigInteger.ONE);
        }
        BigInteger den = BigInteger.TEN.pow(valeur.scale());
        return new Rationnel(valeur.unscaledValue(), den);
    }

    public static Rationnel de(long entier) {
        return new Rationnel(BigInteger.valueOf(entier), BigInteger.ONE);
    }

    public Rationnel additionner(Rationnel autre) {
        BigInteger num = this.numerateur.multiply(autre.denominateur)
                .add(autre.numerateur.multiply(this.denominateur));
        BigInteger den = this.denominateur.multiply(autre.denominateur);
        return new Rationnel(num, den);
    }

    public Rationnel multiplier(Rationnel autre) {
        return new Rationnel(this.numerateur.multiply(autre.numerateur),
                this.denominateur.multiply(autre.denominateur));
    }

    public Rationnel diviser(Rationnel autre) {
        if (autre.estZero()) {
            throw new IllegalArgumentException("Division par zéro.");
        }
        return new Rationnel(this.numerateur.multiply(autre.denominateur),
                this.denominateur.multiply(autre.numerateur));
    }

    public boolean estZero() {
        return numerateur.signum() == 0;
    }

    public Rationnel max(Rationnel autre) {
        return this.compareTo(autre) >= 0 ? this : autre;
    }

    /** Arrondi au centième, moitié vers le haut (modele-mathematique.pdf §6.3). */
    public BigDecimal arrondirCentieme() {
        return arrondir(2);
    }

    public BigDecimal arrondir(int decimales) {
        return new BigDecimal(numerateur)
                .divide(new BigDecimal(denominateur), decimales, RoundingMode.HALF_UP);
    }

    @Override
    public int compareTo(Rationnel autre) {
        return this.numerateur.multiply(autre.denominateur)
                .compareTo(autre.numerateur.multiply(this.denominateur));
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Rationnel autre)) {
            return false;
        }
        return numerateur.equals(autre.numerateur) && denominateur.equals(autre.denominateur);
    }

    @Override
    public int hashCode() {
        return Objects.hash(numerateur, denominateur);
    }

    @Override
    public String toString() {
        return numerateur + "/" + denominateur;
    }
}
