package com.yowyob.teachingeducation.vente.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Contraintes de l'offre (modèle mathématique, définition 2.1 et § 2.7). */
class OffreTest {

    private final UUID cours = UUID.randomUUID();

    private static UniteTarifee unite(long prix) {
        return new UniteTarifee(UUID.randomUUID(), prix);
    }

    @Test
    void uneOffreValideEstAcceptee() {
        Offre offre = new Offre(cours, List.of(unite(8_000), unite(8_000), unite(1_000), unite(1_000),
                unite(1_000), unite(1_000)), 11_000);

        assertThat(offre.sommePrixBase()).isEqualTo(20_000);
        assertThat(offre.valeurFacturable(offre.idsUnites())).isEqualTo(11_000);
    }

    @Test
    void lesBornesSontIncluses() {
        new Offre(cours, List.of(unite(5_000), unite(5_000)), 5_000);   // P = S/2
        new Offre(cours, List.of(unite(5_000), unite(5_000)), 10_000);  // P = S
    }

    @Test
    void unPrixCompletInferieurALaMoitieEstRefuse() {
        // § 2.7 : avec r > ½, détenir 80 % du cours vaudrait plus que le cours complet.
        assertThatThrownBy(() -> new Offre(cours, List.of(unite(10_000), unite(10_000)), 8_000))
                .isInstanceOfSatisfying(OffreInvalideException.class, e ->
                        assertThat(e.codes()).contains(OffreInvalideException.PRIX_COMPLET_TROP_BAS));
    }

    @Test
    void unPrixCompletSuperieurALaSommeEstRefuse() {
        assertThatThrownBy(() -> new Offre(cours, List.of(unite(1_000), unite(1_000)), 2_500))
                .isInstanceOfSatisfying(OffreInvalideException.class, e ->
                        assertThat(e.codes()).containsExactly(OffreInvalideException.PRIX_COMPLET_TROP_HAUT));
    }

    @Test
    void uneUnitePlusChereQueLeCoursEstRefusee() {
        // S = 10 000, P = 6 000 respecte S/2 ≤ P ≤ S, mais une unité coûte 9 000 > P.
        assertThatThrownBy(() -> new Offre(cours, List.of(unite(9_000), unite(1_000)), 6_000))
                .isInstanceOfSatisfying(OffreInvalideException.class, e ->
                        assertThat(e.codes()).containsExactly(OffreInvalideException.UNITE_PLUS_CHERE_QUE_LE_COURS));
    }

    @Test
    void unCoursGratuitNePassePasParLaVente() {
        assertThatThrownBy(() -> new Offre(cours, List.of(unite(0), unite(0)), 0))
                .isInstanceOfSatisfying(OffreInvalideException.class, e ->
                        assertThat(e.codes()).contains(OffreInvalideException.OFFRE_GRATUITE));
    }

    @Test
    void uneOffreSansUniteOuAvecUneUniteEnDoubleEstRefusee() {
        assertThatThrownBy(() -> new Offre(cours, List.of(), 1_000))
                .isInstanceOfSatisfying(OffreInvalideException.class, e ->
                        assertThat(e.codes()).containsExactly(OffreInvalideException.OFFRE_SANS_UNITE));

        UniteTarifee a = unite(1_000);
        assertThatThrownBy(() -> new Offre(cours, List.of(a, a), 1_500))
                .isInstanceOfSatisfying(OffreInvalideException.class, e ->
                        assertThat(e.codes()).containsExactly(OffreInvalideException.UNITE_EN_DOUBLE));
    }

    @Test
    void unPrixDUniteNegatifEstRefuse() {
        assertThatThrownBy(() -> unite(-1))
                .isInstanceOfSatisfying(OffreInvalideException.class, e ->
                        assertThat(e.codes()).containsExactly(OffreInvalideException.PRIX_UNITE_NEGATIF));
    }

    @Test
    void uneUniteGratuiteNeChangePasLaValeur() {
        UniteTarifee a = unite(4_000);
        UniteTarifee gratuite = unite(0);
        Offre offre = new Offre(cours, List.of(a, unite(4_000), gratuite), 6_000);

        assertThat(offre.valeurFacturable(List.of(gratuite.uniteId()))).isZero();
        assertThat(offre.valeurFacturable(List.of(a.uniteId(), gratuite.uniteId())))
                .isEqualTo(offre.valeurFacturable(List.of(a.uniteId())));
    }
}
