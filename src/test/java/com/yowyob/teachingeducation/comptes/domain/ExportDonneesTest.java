package com.yowyob.teachingeducation.comptes.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class ExportDonneesTest {

    private static final Instant T0 = Instant.parse("2026-12-27T10:00:00Z");

    @Test
    void uneDemandeDevientPretePourLaDureeDeConservation() {
        ExportDonnees demande = ExportDonnees.demande("u1", T0);
        ExportDonnees pret = demande.pret(T0.plusSeconds(5), Duration.ofDays(7), 1234);

        assertThat(demande.etat()).isEqualTo(ExportDonnees.Etat.EN_PREPARATION);
        assertThat(pret.etat()).isEqualTo(ExportDonnees.Etat.PRET);
        assertThat(pret.id()).isEqualTo(demande.id());
        assertThat(pret.disponibleJusquAu()).isEqualTo(T0.plusSeconds(5).plus(Duration.ofDays(7)));
        assertThat(pret.tailleOctets()).isEqualTo(1234);
    }

    @Test
    void unExportPretEstExpireASonEcheance() {
        ExportDonnees pret = ExportDonnees.demande("u1", T0).pret(T0, Duration.ofDays(7), 10);

        assertThat(pret.estExpire(T0.plus(Duration.ofDays(7)).minusSeconds(1))).isFalse();
        assertThat(pret.estExpire(T0.plus(Duration.ofDays(7)))).isTrue();
        assertThat(ExportDonnees.demande("u1", T0).estExpire(T0.plus(Duration.ofDays(30)))).isFalse();
    }

    @Test
    void seulUnExportEnPreparationPeutDevenirPret() {
        ExportDonnees pret = ExportDonnees.demande("u1", T0).pret(T0, Duration.ofDays(7), 10);

        assertThatThrownBy(() -> pret.pret(T0, Duration.ofDays(7), 10)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void lesEtatsIncoherentsSontRefuses() {
        ExportDonnees d = ExportDonnees.demande("u1", T0);
        assertThatThrownBy(() -> new ExportDonnees(d.id(), "u1", ExportDonnees.Etat.PRET, T0, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ExportDonnees(d.id(), "u1", ExportDonnees.Etat.PRET, T0, T0.minusSeconds(1),
                T0, 1L)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ExportDonnees.demande(" ", T0)).isInstanceOf(IllegalArgumentException.class);
    }
}
