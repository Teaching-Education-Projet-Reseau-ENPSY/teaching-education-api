package com.yowyob.teachingeducation.comptes.domain;

import java.time.LocalDate;

/**
 * Version en vigueur de la politique de confidentialité. Une nouvelle version rend un nouveau
 * consentement nécessaire : chaque consentement porte la version qu'il accepte.
 */
public record PolitiqueConfidentialite(String version, LocalDate enVigueurDepuis) {

    public PolitiqueConfidentialite {
        Consentement.verifierVersion(version);
        if (enVigueurDepuis == null) {
            throw new IllegalArgumentException("La date d'entrée en vigueur de la politique est obligatoire.");
        }
    }

    public boolean estAcceptee(Consentement consentement) {
        return consentement != null
                && consentement.document() == DocumentConsentement.POLITIQUE_CONFIDENTIALITE
                && consentement.version().equals(version);
    }
}
