package com.yowyob.teachingeducation.comptes.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ConsentementTest {

    private final PolitiqueConfidentialite politique = new PolitiqueConfidentialite("2026-12", LocalDate.of(2026, 12, 1));

    @Test
    void unConsentementNeufEstDateEtPorteSaVersion() {
        Consentement c = Consentement.nouveau("u1", DocumentConsentement.POLITIQUE_CONFIDENTIALITE, "2026-12");

        assertThat(c.id()).isNotNull();
        assertThat(c.accepteLe()).isNotNull();
        assertThat(politique.estAcceptee(c)).isTrue();
    }

    @Test
    void laDateEstTronqueeALaMicrosecondeCommeEnBase() {
        Consentement c = Consentement.nouveau("u1", DocumentConsentement.POLITIQUE_CONFIDENTIALITE, "2026-12");

        assertThat(c.accepteLe().getNano() % 1_000).isZero();
    }

    @Test
    void unConsentementAUneAncienneVersionNeVautPasPourLaNouvelle() {
        Consentement ancien = Consentement.nouveau("u1", DocumentConsentement.POLITIQUE_CONFIDENTIALITE, "2026-06");

        assertThat(politique.estAcceptee(ancien)).isFalse();
        assertThat(politique.estAcceptee(null)).isFalse();
    }

    @Test
    void laVersionEstObligatoireEtBornee() {
        assertThatThrownBy(() -> Consentement.nouveau("u1", DocumentConsentement.POLITIQUE_CONFIDENTIALITE, " "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Consentement.nouveau("u1", DocumentConsentement.POLITIQUE_CONFIDENTIALITE, "x".repeat(21)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PolitiqueConfidentialite("", LocalDate.now()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void lUtilisateurEstObligatoire() {
        assertThatThrownBy(() -> Consentement.nouveau(null, DocumentConsentement.POLITIQUE_CONFIDENTIALITE, "2026-12"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Consentement.nouveau("u".repeat(65), DocumentConsentement.POLITIQUE_CONFIDENTIALITE, "2026-12"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
