package com.yowyob.teachingeducation.vente.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** PLATFORM = prix × taux arrondi à l'unité (demi vers le haut) ; MERCHANT = prix − PLATFORM. */
class PartsSequestreTest {

    @Test
    void lExempleDuDocumentDuSequestre() {
        PartsSequestre p = PartsSequestre.calculer(2_500, new BigDecimal("0.05"));

        assertThat(p.partPlateforme()).isEqualTo(125);
        assertThat(p.partVendeur()).isEqualTo(2_375);
        assertThat(p.taux()).isEqualTo(new BigDecimal("0.05"));
    }

    @Test
    void laCommissionEstArrondieALUniteDemiVersLeHaut() {
        // 1 999 × 30 % = 599,7 → 600 ; 1 005 × 10 % = 100,5 → 101 ; 1 004 × 10 % = 100,4 → 100.
        assertThat(PartsSequestre.calculer(1_999, new BigDecimal("0.30")).partPlateforme()).isEqualTo(600);
        assertThat(PartsSequestre.calculer(1_005, new BigDecimal("0.10")).partPlateforme()).isEqualTo(101);
        assertThat(PartsSequestre.calculer(1_004, new BigDecimal("0.10")).partPlateforme()).isEqualTo(100);
    }

    @Test
    void lesPartsFontToujoursExactementLePrix() {
        BigDecimal[] taux = {BigDecimal.ZERO, new BigDecimal("0.05"), new BigDecimal("0.125"), new BigDecimal("0.3"),
            new BigDecimal("0.999")};
        for (long prix = 0; prix <= 5_000; prix += 7) {
            for (BigDecimal t : taux) {
                PartsSequestre p = PartsSequestre.calculer(prix, t);
                assertThat(p.partVendeur() + p.partPlateforme()).isEqualTo(prix);
                assertThat(p.partVendeur()).isGreaterThanOrEqualTo(0);
                assertThat(p.partPlateforme()).isGreaterThanOrEqualTo(0);
            }
        }
    }

    @Test
    void unTauxHorsBornesEstRefuse() {
        assertThatThrownBy(() -> PartsSequestre.calculer(1_000, BigDecimal.ONE)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PartsSequestre.calculer(1_000, new BigDecimal("-0.01")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PartsSequestre(1_000, 900, 50, BigDecimal.ZERO)).isInstanceOf(IllegalArgumentException.class);
    }
}
