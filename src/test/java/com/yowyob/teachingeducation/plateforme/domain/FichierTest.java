package com.yowyob.teachingeducation.plateforme.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FichierTest {

    private final UUID institution = UUID.randomUUID();

    @Test
    void unJustificatifPdfEstAccepte() {
        Fichier f = Fichier.nouveau("file-kernel-1", institution, "u1", UsageFichier.JUSTIFICATIF, "diplome.pdf",
                "application/pdf", 1024);
        assertThat(f.appartientA(institution)).isTrue();
        assertThat(f.estPublic()).isFalse();
        assertThat(f.estProprietaire("u1")).isTrue();
    }

    @Test
    void unTypeMimeRefuseEstRejete() {
        assertThatThrownBy(() -> Fichier.nouveau("k", institution, "u1", UsageFichier.AVATAR, "x.exe",
                "application/x-msdownload", 100)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void uneTailleExcessiveEstRejetee() {
        assertThatThrownBy(() -> Fichier.nouveau("k", institution, "u1", UsageFichier.AVATAR, "photo.jpg",
                "image/jpeg", UsageFichier.AVATAR.tailleMaxOctets() + 1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void unLienSigneEstBorneAQuinzeMinutes() {
        LienSigne lien = LienSigne.de(UUID.randomUUID(), "https://files.example/x", Duration.ofHours(2));
        assertThat(lien.expireLe()).isBefore(java.time.Instant.now().plus(LienSigne.DUREE_MAX).plusSeconds(2));
    }
}
