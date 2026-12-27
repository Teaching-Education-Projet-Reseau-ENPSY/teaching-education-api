package com.yowyob.teachingeducation.comptes.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class SuppressionCompteTest {

    private static final Instant T0 = Instant.parse("2026-12-23T10:00:00Z");

    @Test
    void uneDemandeDiffereeSEffectuePlusTardEnGardantSonMotif() {
        SuppressionCompte d = SuppressionCompte.differee("u1", SuppressionCompte.Motif.VERSEMENT_EN_COURS, T0);
        SuppressionCompte e = d.effectuer(T0.plusSeconds(3600));

        assertThat(d.estEffectuee()).isFalse();
        assertThat(e.estEffectuee()).isTrue();
        assertThat(e.demandeeLe()).isEqualTo(T0);
        assertThat(e.effectueeLe()).isEqualTo(T0.plusSeconds(3600));
        assertThat(e.motif()).isEqualTo(SuppressionCompte.Motif.VERSEMENT_EN_COURS);
        assertThat(e.effectuer(T0.plusSeconds(7200))).isEqualTo(e);
    }

    @Test
    void desEtatsIncoherentsSontRefuses() {
        assertThatThrownBy(() -> new SuppressionCompte("u1", SuppressionCompte.Etat.DIFFEREE, null, T0, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SuppressionCompte("u1", SuppressionCompte.Etat.EFFECTUEE, null, T0, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SuppressionCompte("u1", SuppressionCompte.Etat.EFFECTUEE, null, T0, T0.minusSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SuppressionCompte.effectuee(" ", T0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void uneSuppressionEffectueeResteATransmettreAuKernelJusquASaTransmission() {
        SuppressionCompte d = SuppressionCompte.differee("u1", SuppressionCompte.Motif.VERSEMENT_EN_COURS, T0);
        assertThat(d.aTransmettreAuKernel()).isFalse(); // pas encore supprimée chez nous
        assertThatThrownBy(() -> d.transmiseAuKernel(T0)).isInstanceOf(IllegalStateException.class);

        SuppressionCompte e = d.effectuer(T0.plusSeconds(60));
        assertThat(e.aTransmettreAuKernel()).isTrue();

        SuppressionCompte t = e.transmiseAuKernel(T0.plusSeconds(120));
        assertThat(t.aTransmettreAuKernel()).isFalse();
        assertThat(t.transmiseKernelLe()).isEqualTo(T0.plusSeconds(120));
        assertThat(t.transmiseAuKernel(T0.plusSeconds(300))).isEqualTo(t); // sans effet une seconde fois
    }

    @Test
    void uneTransmissionAuKernelIncoherenteEstRefusee() {
        assertThatThrownBy(() -> new SuppressionCompte("u1", SuppressionCompte.Etat.DIFFEREE,
                SuppressionCompte.Motif.VERSEMENT_EN_COURS, T0, null, T0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SuppressionCompte("u1", SuppressionCompte.Etat.EFFECTUEE, null, T0, T0, T0.minusSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
