package com.yowyob.teachingeducation.vente.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Paiement par séquestre (docs/kernel/sequestre.md) : parts figées, états, une préparation par commande. */
class PaiementTest {

    private static final Instant T0 = Instant.parse("2027-01-10T09:00:00Z");
    private static final Paiement.Portefeuilles PF = new Paiement.Portefeuilles("w-acheteur", "w-vendeur", "w-plateforme");

    private static Commande commande(long montant) {
        LigneDevis l = new LigneDevis(UUID.randomUUID(), "v1", 1, Set.of(UUID.randomUUID()), false, montant, montant, 0,
                false, "e");
        return Commande.depuis(DevisAchat.nouveau("awa", List.of(l), T0, Duration.ofMinutes(15)), T0,
                Duration.ofHours(24));
    }

    private static Paiement prepare(Commande c) {
        return Paiement.preparer(null, c, "org-v1", PartsSequestre.calculer(c.montantAPayer(), new BigDecimal("0.05")),
                PF, T0);
    }

    @Test
    void laPreparationFigeLesPartsEtLesPortefeuilles() {
        Commande c = commande(2_500);

        Paiement p = prepare(c);

        assertThat(p.etat()).isEqualTo(EtatPaiement.PREPARE);
        assertThat(p.montant()).isEqualTo(2_500);
        assertThat(p.parts().partVendeur()).isEqualTo(2_375);
        assertThat(p.parts().partPlateforme()).isEqualTo(125);
        assertThat(p.devise()).isEqualTo("XAF");
        assertThat(p.organisationVendeur()).isEqualTo("org-v1");
        assertThat(p.vendeurId()).isEqualTo("v1");
        assertThat(p.portefeuilles()).isEqualTo(PF);
    }

    @Test
    void uneTentativeAbandonneeGardeSonIdentifiant() {
        Commande c = commande(1_000);
        Paiement abandonne = prepare(c).enCours(T0).abandonne(Paiement.CODE_REFUSE);

        Paiement nouveau = Paiement.preparer(abandonne.id(), c, "org-v1", PartsSequestre.calculer(1_000,
                BigDecimal.ZERO), PF, T0);

        assertThat(abandonne.preparable()).isTrue();
        assertThat(nouveau.id()).isEqualTo(abandonne.id());
        assertThat(nouveau.motif()).isNull();
    }

    @Test
    void lesTransitionsSuiventLeDiagramme() {
        Paiement enCours = prepare(commande(1_000)).enCours(T0);
        Paiement tenu = enCours.tenu("esc-1", T0);

        assertThat(enCours.etat()).isEqualTo(EtatPaiement.EN_COURS);
        assertThat(enCours.enCoursDepuis()).isEqualTo(T0);
        assertThat(tenu.etat()).isEqualTo(EtatPaiement.TENU);
        assertThat(tenu.sequestreId()).isEqualTo("esc-1");
        assertThat(tenu.liberation().libere(T0).etat()).isEqualTo(EtatPaiement.LIBERE);
        Paiement rembourse = tenu.remboursement(Paiement.DOUBLON).rembourse(T0);
        assertThat(rembourse.etat()).isEqualTo(EtatPaiement.REMBOURSE);
        assertThat(rembourse.motif()).isEqualTo(Paiement.DOUBLON);
        assertThat(enCours.abandonne(Paiement.SOLDE_INSUFFISANT).etat()).isEqualTo(EtatPaiement.ABANDONNE);

        // Une décision n'est jamais changée ; un séquestre n'est jamais libéré deux fois.
        assertThatThrownBy(() -> tenu.liberation().remboursement(Paiement.DOUBLON))
                .isInstanceOf(TransitionInterditeException.class);
        assertThatThrownBy(() -> tenu.liberation().libere(T0).liberation())
                .isInstanceOf(TransitionInterditeException.class);
        assertThatThrownBy(() -> tenu.abandonne(Paiement.AUCUN_SEQUESTRE))
                .isInstanceOf(TransitionInterditeException.class);
        assertThatThrownBy(() -> enCours.enCours(T0)).isInstanceOf(TransitionInterditeException.class);
        assertThatThrownBy(() -> enCours.tenu(" ", T0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void seuleUneCommandePayableSePrepare() {
        Commande c = commande(1_000);

        assertThatThrownBy(() -> prepare(c.enPaiement())).isInstanceOf(TransitionInterditeException.class);
        assertThatThrownBy(() -> Paiement.preparer(null, c, "org", PartsSequestre.calculer(999, BigDecimal.ZERO), PF,
                T0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Paiement.preparer(null, c, "org", PartsSequestre.calculer(1_000, BigDecimal.ZERO), PF,
                T0.plus(Duration.ofHours(25)))).isInstanceOf(TransitionInterditeException.class);
    }

    @Test
    void uneCommandeGratuiteSeRegleSansSequestre() {
        Paiement p = Paiement.sansSequestre(commande(0), T0);

        assertThat(p.etat()).isEqualTo(EtatPaiement.LIBERE);
        assertThat(p.montant()).isZero();
        assertThat(p.sequestreId()).isNull();
        assertThatThrownBy(() -> Paiement.sansSequestre(commande(10), T0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void unEtatInconnuNEstNiTenuNiRendu() {
        Sequestre inconnu = new Sequestre("e", Sequestre.Statut.INCONNU, "PENDING", 10L, null, null);
        assertThat(inconnu.inconnu()).isTrue();
        assertThat(inconnu.argentPreleve()).isFalse();
        assertThat(new Sequestre("e", Sequestre.Statut.TENU, 10).argentPreleve()).isTrue();
        assertThat(new Sequestre("e", Sequestre.Statut.REMBOURSE, 10).argentPreleve()).isFalse();
    }

    @Test
    void unSequestreNeConcordeQueSiMontantEtPartsSontLesMemes() {
        Paiement p = prepare(commande(2_500)).enCours(T0);

        assertThat(new Sequestre("e", Sequestre.Statut.TENU, "HELD", 2_500L, 2_375L, 125L).concorde(p)).isTrue();
        // Ce que le Kernel ne donne pas n'est pas comparé.
        assertThat(new Sequestre("e", Sequestre.Statut.TENU, "HELD", null, null, null).concorde(p)).isTrue();
        assertThat(new Sequestre("e", Sequestre.Statut.TENU, "HELD", 2_400L, null, null).concorde(p)).isFalse();
        assertThat(new Sequestre("e", Sequestre.Statut.TENU, "HELD", 2_500L, 2_400L, 100L).concorde(p)).isFalse();
    }

    @Test
    void unSequestreRenduSansAvoirEteTenuLaisseRepreparer() {
        Paiement enCours = prepare(commande(1_000)).enCours(T0);

        Paiement aRendre = enCours.aRendreSansTenue("e1");
        Paiement rendu = aRendre.rembourse(T0);
        Paiement apresTenue = enCours.tenu("e1", T0).remboursement(Paiement.DOUBLON).rembourse(T0);

        assertThat(aRendre.etat()).isEqualTo(EtatPaiement.REMBOURSEMENT);
        assertThat(aRendre.motif()).isEqualTo(Paiement.PANNE);
        assertThat(aRendre.sequestreId()).isEqualTo("e1");
        assertThat(rendu.preparable()).isTrue();
        assertThat(apresTenue.preparable()).isFalse();
    }

    @Test
    void unAdministrateurNeRembourseQuAvantLaLiberation() {
        Paiement tenu = prepare(commande(1_000)).enCours(T0).tenu("e1", T0);

        assertThat(tenu.remboursementParAdministrateur().motif()).isEqualTo(Paiement.PANNE);
        assertThat(tenu.liberation().remboursementParAdministrateur().etat()).isEqualTo(EtatPaiement.REMBOURSEMENT);
        assertThatThrownBy(() -> tenu.liberation().libere(T0).remboursementParAdministrateur())
                .isInstanceOf(TransitionInterditeException.class);
    }
}
