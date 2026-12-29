package com.yowyob.teachingeducation.institutions.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Jeton d'invitation en clair, uniquement pendant l'envoi, avec son empreinte SHA-256.
 *
 * <p>La valeur en clair n'est jamais persistée ni journalisée ; seule l'empreinte est conservée.</p>
 */
public record JetonInvitation(String valeur, String empreinte) {

    private static final SecureRandom ALEATOIRE = new SecureRandom();

    public JetonInvitation {
        if (valeur == null || valeur.isBlank()) {
            throw new IllegalArgumentException("Le jeton d'invitation est obligatoire.");
        }
        if (empreinte == null || !empreinte.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("L'empreinte du jeton d'invitation est invalide.");
        }
    }

    public static JetonInvitation generer() {
        byte[] octets = new byte[32];
        ALEATOIRE.nextBytes(octets);
        String valeur = Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
        return new JetonInvitation(valeur, empreinte(valeur));
    }

    public static String empreinte(String valeur) {
        if (valeur == null || valeur.isBlank()) {
            throw new IllegalArgumentException("Le jeton d'invitation est obligatoire.");
        }
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(valeur.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte octet : hash) {
                hex.append(String.format("%02x", octet & 0xff));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible.", e);
        }
    }
}
