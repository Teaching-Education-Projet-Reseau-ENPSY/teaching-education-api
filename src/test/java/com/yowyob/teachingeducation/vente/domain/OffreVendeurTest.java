package com.yowyob.teachingeducation.vente.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * CU35 (RF-VTE-01) : l'offre couvre exactement les unités publiées, elle est versionnée, elle porte
 * un mode de vente et des aperçus ; devis d'un article ; cours complet et unités ajoutées ensuite.
 */
class OffreVendeurTest {

    private static final Instant T0 = Instant.parse("2027-01-10T09:00:00Z");
    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final CoursVendable cours = new CoursVendable(UUID.randomUUID(), "vendeur", 1, true, Set.of(a, b));

    private OffreVendeur offre(ModeVente mode) {
        return OffreVendeur.fixer(cours, null, List.of(new UniteTarifee(a, 8_000), new UniteTarifee(b, 8_000)),
                11_000, mode, Set.of(), T0);
    }

    @Test
    void lOffreEstVersionnee() {
        OffreVendeur v1 = offre(ModeVente.MIXTE);
        OffreVendeur v2 = OffreVendeur.fixer(cours, v1,
                List.of(new UniteTarifee(a, 9_000), new UniteTarifee(b, 8_000)), 12_000, ModeVente.MIXTE, Set.of(), T0);

        assertThat(v1.version()).isEqualTo(1);
        assertThat(v2.version()).isEqualTo(2);
        assertThat(v2.couvre(cours)).isTrue();
    }

    @Test
    void chaqueUnitePublieeDoitAvoirUnPrix() {
        assertThatThrownBy(() -> OffreVendeur.fixer(cours, null, List.of(new UniteTarifee(a, 8_000)), 6_000,
                ModeVente.MIXTE, Set.of(), T0))
                .isInstanceOfSatisfying(OffreInvalideException.class, e ->
                        assertThat(e.codes()).containsExactly(OffreInvalideException.UNITES_DU_COURS));
    }

    @Test
    void uneOffreDevientIncompleteQuandLeCoursGagneUneUnite() {
        CoursVendable v2 = new CoursVendable(cours.coursId(), "vendeur", 2, true, Set.of(a, b, UUID.randomUUID()));

        assertThat(offre(ModeVente.MIXTE).couvre(v2)).isFalse();
    }

    @Test
    void lesApercusSontDesUnitesDuCours() {
        OffreVendeur avecApercu = OffreVendeur.fixer(cours, null,
                List.of(new UniteTarifee(a, 8_000), new UniteTarifee(b, 8_000)), 11_000, ModeVente.MIXTE, Set.of(a), T0);
        assertThat(avecApercu.apercus()).containsExactlyInAnyOrder(a);

        assertThatThrownBy(() -> OffreVendeur.fixer(cours, null,
                List.of(new UniteTarifee(a, 8_000), new UniteTarifee(b, 8_000)), 11_000, ModeVente.MIXTE,
                Set.of(UUID.randomUUID()), T0))
                .isInstanceOfSatisfying(OffreInvalideException.class, e ->
                        assertThat(e.codes()).containsExactly(OffreInvalideException.APERCU_HORS_COURS));
    }

    @Test
    void unPrixTropEleveEstRefuse() {
        assertThatThrownBy(() -> new UniteTarifee(a, 100_000_000_000_000L))
                .isInstanceOfSatisfying(OffreInvalideException.class, e ->
                        assertThat(e.codes()).containsExactly(OffreInvalideException.PRIX_TROP_ELEVE));
    }

    @Test
    void leModeDeVenteFiltreLesArticles() {
        SituationAcheteur vierge = SituationAcheteur.vierge("awa", cours.coursId());

        // COMPLET : tout le cours ou rien.
        assertThatThrownBy(() -> LigneDevis.depuis(cours, offre(ModeVente.COMPLET), vierge, Set.of(a), false))
                .isInstanceOfSatisfying(PanierInvalideException.class, e ->
                        assertThat(e.code()).isEqualTo(PanierInvalideException.MODE_VENTE_COMPLET));
        assertThat(LigneDevis.depuis(cours, offre(ModeVente.COMPLET), vierge, Set.of(a, b), true).prix())
                .isEqualTo(11_000);

        // UNITES : pas d'article « cours complet », ni de proposition.
        assertThatThrownBy(() -> LigneDevis.depuis(cours, offre(ModeVente.UNITES), vierge, Set.of(a, b), true))
                .isInstanceOfSatisfying(PanierInvalideException.class, e ->
                        assertThat(e.code()).isEqualTo(PanierInvalideException.MODE_VENTE_UNITES));
        SituationAcheteur avecA = new SituationAcheteur("awa", cours.coursId(), Set.of(a), 8_000, false);
        assertThat(LigneDevis.depuis(cours, offre(ModeVente.UNITES), avecA, Set.of(b), false).proposerCoursComplet())
                .isFalse();
    }

    @Test
    void uneLigneDeDevisRetientLaVersionDesDroits() {
        SituationAcheteur awa = new SituationAcheteur("awa", cours.coursId(), Set.of(a), 8_000, false);

        LigneDevis l = LigneDevis.depuis(cours, offre(ModeVente.MIXTE), awa, Set.of(b), false);

        assertThat(l.prix()).isEqualTo(3_000);
        assertThat(l.complement()).isEqualTo(3_000);
        assertThat(l.empreinteDroits()).isEqualTo(awa.empreinte());
        assertThat(LigneCommande.depuis(l).empreinteDroits()).isEqualTo(awa.empreinte());
        assertThat(new SituationAcheteur("awa", cours.coursId(), Set.of(a, b), 11_000, false).empreinte())
                .isNotEqualTo(awa.empreinte());
    }

    @Test
    void apresLeCoursCompletUneUniteAjouteeEstDejaPossedee() {
        // Point 11 de la revue : règle 2.6, les unités ajoutées plus tard sont acquises sans frais.
        UUID ajoutee = UUID.randomUUID();
        CoursVendable v2 = new CoursVendable(cours.coursId(), "vendeur", 2, true, Set.of(a, b, ajoutee));
        OffreVendeur offreV2 = OffreVendeur.fixer(v2, offre(ModeVente.MIXTE), List.of(new UniteTarifee(a, 8_000),
                new UniteTarifee(b, 8_000), new UniteTarifee(ajoutee, 2_000)), 12_000, ModeVente.MIXTE, Set.of(), T0);
        SituationAcheteur complet = new SituationAcheteur("awa", cours.coursId(), Set.of(a, b), 11_000, true);

        assertThat(complet.pour(v2).detenues()).containsExactlyInAnyOrder(a, b, ajoutee);
        assertThatThrownBy(() -> LigneDevis.depuis(v2, offreV2, complet, Set.of(ajoutee), false))
                .isInstanceOfSatisfying(PanierInvalideException.class, e ->
                        assertThat(e.code()).isEqualTo(PanierInvalideException.UNITE_DEJA_DETENUE));
        // Sans l'achat du cours complet, la même unité serait facturée.
        SituationAcheteur deuxUnites = new SituationAcheteur("awa", cours.coursId(), Set.of(a, b), 11_000, false);
        assertThat(LigneDevis.depuis(v2, offreV2, deuxUnites, Set.of(ajoutee), false).prix()).isEqualTo(741);
    }
}
