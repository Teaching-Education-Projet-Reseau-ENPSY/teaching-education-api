package com.yowyob.teachingeducation.catalogue.domain;

import java.security.SecureRandom;
import java.util.Locale;

/**
 * Code public d'un document (RF-CRT-02) : 20 caractères en base 32 (alphabet RFC 4648), soit
 * 100 bits tirés par {@link SecureRandom}. Impossible à deviner ; tirets et espaces ignorés à la saisie.
 */
public final class CodeDocument {

    public static final int LONGUEUR = 20;
    private static final char[] ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();
    private static final SecureRandom HASARD = new SecureRandom();

    private CodeDocument() {
    }

    public static String nouveau() {
        char[] code = new char[LONGUEUR];
        for (int i = 0; i < LONGUEUR; i++) {
            code[i] = ALPHABET[HASARD.nextInt(ALPHABET.length)];
        }
        return new String(code);
    }

    /** Code saisi, normalisé ; {@code null} s'il ne peut pas être un code (inutile d'interroger la base). */
    public static String normaliser(String saisi) {
        if (saisi == null) {
            return null;
        }
        String code = saisi.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        return code.matches("[A-Z2-7]{" + LONGUEUR + "}") ? code : null;
    }

    /** Lisible : groupes de quatre séparés par des tirets. */
    public static String lisible(String code) {
        return code.replaceAll("(.{4})(?!$)", "$1-");
    }
}
