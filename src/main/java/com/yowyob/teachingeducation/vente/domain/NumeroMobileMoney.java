package com.yowyob.teachingeducation.vente.domain;

/** Numéro de téléphone Mobile Money au Cameroun : 9 chiffres commençant par 6 (indicatif 237 accepté). */
public final class NumeroMobileMoney {

    private NumeroMobileMoney() {
    }

    public static String normaliser(String saisi) {
        if (saisi == null) {
            throw new IllegalArgumentException("Le numéro Mobile Money est obligatoire.");
        }
        String chiffres = saisi.replaceAll("[\\s.\\-]", "");
        if (chiffres.startsWith("+")) {
            chiffres = chiffres.substring(1);
        }
        if (chiffres.startsWith("00237")) {
            chiffres = chiffres.substring(5);
        } else if (chiffres.startsWith("237") && chiffres.length() == 12) {
            chiffres = chiffres.substring(3);
        }
        if (!chiffres.matches("6\\d{8}")) {
            throw new IllegalArgumentException("Numéro Mobile Money invalide : 9 chiffres commençant par 6.");
        }
        return chiffres;
    }
}
