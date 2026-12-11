package com.yowyob.teachingeducation.vente.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Exemples chiffrés du modèle mathématique : § 2.6 (cours de six unités), remarque 2.16 et
 * changements de prix (§ 2.8, propriété 3.2).
 */
class TarificationTest {

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID c = UUID.randomUUID();
    private final UUID d = UUID.randomUUID();
    private final UUID e = UUID.randomUUID();
    private final UUID f = UUID.randomUUID();

    /** § 2.6 : A et B à 8 000, C à F à 1 000, cours complet à 11 000 (S = 20 000, r = 0,45). */
    private Offre coursDeSixUnites() {
        return new Offre(UUID.randomUUID(), List.of(
                new UniteTarifee(a, 8_000), new UniteTarifee(b, 8_000),
                new UniteTarifee(c, 1_000), new UniteTarifee(d, 1_000),
                new UniteTarifee(e, 1_000), new UniteTarifee(f, 1_000)), 11_000);
    }

    @Test
    void lExempleDuModeleEstRetrouveAuFrancPres() {
        Offre offre = coursDeSixUnites();

        Devis achatA = Tarification.devis(offre, Set.of(), 0, Set.of(a));
        assertThat(achatA.prix()).isEqualTo(8_000);

        Devis achatB = Tarification.devis(offre, Set.of(a), 8_000, Set.of(b));
        assertThat(achatB.prix()).isEqualTo(2_240);
        assertThat(achatB.economie()).isEqualTo(5_760);

        Devis achatCDE = Tarification.devis(offre, Set.of(a, b), 10_240, Set.of(c, d, e));
        assertThat(achatCDE.prix()).isEqualTo(638);

        Devis achatF = Tarification.devis(offre, Set.of(a, b, c, d, e), 10_878, Set.of(f));
        assertThat(achatF.prix()).isEqualTo(122);

        assertThat(8_000 + 2_240 + 638 + 122).isEqualTo(offre.prixComplet());
    }

    @Test
    void acheterAEtBEnUneCommandeCouteLaMemeChose() {
        Offre offre = coursDeSixUnites();

        assertThat(Tarification.devis(offre, Set.of(), 0, Set.of(a, b)).prix()).isEqualTo(10_240);
        // Dans l'autre ordre, c'est A qui profite de la remise.
        assertThat(Tarification.devis(offre, Set.of(b), 8_000, Set.of(a)).prix()).isEqualTo(2_240);
    }

    @Test
    void leCoursCompletNEstPasProposeSousLeSeuil() {
        // A et B détenus (A = 10 240, complément 760) : C, D, E coûtent 638 < 0,9 × 760 = 684.
        Devis devis = Tarification.devis(coursDeSixUnites(), Set.of(a, b), 10_240, Set.of(c, d, e));

        assertThat(devis.complement()).isEqualTo(760);
        assertThat(devis.proposerCoursComplet()).isFalse();
    }

    @Test
    void leCoursCompletEstProposeAuDessusDuSeuil() {
        // A détenu (complément 3 000) : B, C, D, E coûtent 2 878 ≥ 2 700.
        Devis devis = Tarification.devis(coursDeSixUnites(), Set.of(a), 8_000, Set.of(b, c, d, e));

        assertThat(devis.prix()).isEqualTo(2_878);
        assertThat(devis.complement()).isEqualTo(3_000);
        assertThat(devis.proposerCoursComplet()).isTrue();
    }

    @Test
    void unPanierQuiCompleteLeCoursNeProposePasLeCoursComplet() {
        Devis devis = Tarification.devis(coursDeSixUnites(), Set.of(a), 8_000, Set.of(b, c, d, e, f));

        assertThat(devis.prix()).isEqualTo(3_000);
        assertThat(devis.proposerCoursComplet()).isFalse();
    }

    @Test
    void lePassageAuCoursCompletDeduitLesAchatsPasses() {
        assertThat(Tarification.complementCoursComplet(coursDeSixUnites(), Set.of(a, b), 10_240)).isEqualTo(760);
        assertThat(Tarification.complementCoursComplet(coursDeSixUnites(), Set.of(), 0)).isEqualTo(11_000);
    }

    @Test
    void lePrixDUneUnitePeutRemonterQuandUneUniteDomine() {
        // Remarque 2.16 : A = 8 000, B = 1 000, C = 3 000, P = 9 000.
        Offre offre = new Offre(UUID.randomUUID(), List.of(
                new UniteTarifee(a, 8_000), new UniteTarifee(b, 1_000), new UniteTarifee(c, 3_000)), 9_000);

        assertThat(Tarification.devis(offre, Set.of(a), 8_000, Set.of(b)).prix()).isZero();
        assertThat(offre.valeurFacturable(Set.of(a, c))).isEqualTo(8_479);
        assertThat(Tarification.devis(offre, Set.of(a, c), 8_479, Set.of(b)).prix()).isEqualTo(521);
    }

    @Test
    void uneHausseDePrixNEstPasPayeeSurLesUnitesDetenues() {
        Offre avant = coursDeSixUnites();
        Offre apres = new Offre(avant.coursId(), List.of(
                new UniteTarifee(a, 10_000), new UniteTarifee(b, 8_000),
                new UniteTarifee(c, 1_000), new UniteTarifee(d, 1_000),
                new UniteTarifee(e, 1_000), new UniteTarifee(f, 1_000)), 13_000);

        // A payé 8 000 avant la hausse ; A vaut maintenant 10 000 : la valeur acquise suit la hausse.
        Devis devis = Tarification.devis(apres, Set.of(a), 8_000, Set.of(b));
        assertThat(devis.valeurAcquise()).isEqualTo(10_000);
        assertThat(devis.prix()).isEqualTo(apres.valeurFacturable(Set.of(a, b)) - 10_000);
    }

    @Test
    void uneBaisseDePrixNeDonneRienARendreMaisReduitLesAchatsSuivants() {
        Offre apres = new Offre(UUID.randomUUID(), List.of(
                new UniteTarifee(a, 4_000), new UniteTarifee(b, 4_000),
                new UniteTarifee(c, 1_000), new UniteTarifee(d, 1_000),
                new UniteTarifee(e, 1_000), new UniteTarifee(f, 1_000)), 6_000);

        // A et B payés 10 240 au total, alors que le cours complet ne vaut plus que 6 000.
        Devis devis = Tarification.devis(apres, Set.of(a, b), 10_240, Set.of(c));
        assertThat(devis.prix()).isZero();
        assertThat(devis.complement()).isZero();
    }

    @Test
    void unPanierIncoherentEstRefuse() {
        Offre offre = coursDeSixUnites();

        assertThatThrownBy(() -> Tarification.devis(offre, Set.of(a), 8_000, Set.of(a)))
                .isInstanceOfSatisfying(PanierInvalideException.class, ex ->
                        assertThat(ex.code()).isEqualTo(PanierInvalideException.UNITE_DEJA_DETENUE));
        assertThatThrownBy(() -> Tarification.devis(offre, Set.of(), 0, Set.of(UUID.randomUUID())))
                .isInstanceOfSatisfying(PanierInvalideException.class, ex ->
                        assertThat(ex.code()).isEqualTo(PanierInvalideException.UNITE_INCONNUE));
        assertThatThrownBy(() -> Tarification.devis(offre, Set.of(), -1, Set.of(a)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void uneUniteRetireeDuCoursNEstPlusCompteeDansLaValeur() {
        Offre sansF = new Offre(UUID.randomUUID(), List.of(
                new UniteTarifee(a, 8_000), new UniteTarifee(b, 8_000)), 12_000);

        assertThat(Tarification.valeurAcquise(sansF, Set.of(a, f), 0)).isEqualTo(8_000);
    }
}
