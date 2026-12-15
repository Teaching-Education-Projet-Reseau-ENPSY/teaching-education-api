package com.yowyob.teachingeducation.vente.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Figure 2.12 et CU10 : paiement, idempotence, vérification du débit, règle du débit tardif. */
class PaiementTest {

    private static final Instant T0 = Instant.parse("2027-01-10T09:00:00Z");

    private static Commande commande(long montant, long avoir) {
        LigneDevis l = new LigneDevis(UUID.randomUUID(), "v1", 1, Set.of(UUID.randomUUID()), false, montant, montant, 0,
                false, "e");
        return Commande.depuis(DevisAchat.nouveau("awa", List.of(l), T0, Duration.ofMinutes(15)), avoir, T0,
                Duration.ofHours(24));
    }

    @Test
    void unPaiementPorteUneCleDeterministeEtLeResteAPayer() {
        Commande c = commande(10_000, 4_000);

        Paiement p = Paiement.initier(c, Operateur.MTN, "+237 677 12 34 56", T0);

        assertThat(p.etat()).isEqualTo(EtatPaiement.INITIE);
        assertThat(p.montant()).isEqualTo(6_000);
        assertThat(p.devise()).isEqualTo("XAF");
        assertThat(p.numero()).isEqualTo("677123456");
        assertThat(p.cleIdempotence()).isEqualTo(Paiement.cle(c.id())).isEqualTo("commande-" + c.id());
    }

    @Test
    void lesTransitionsSuiventLeDiagramme() {
        Paiement p = Paiement.initier(commande(1_000, 0), Operateur.ORANGE, "699000000", T0);

        assertThat(p.inconnu().etat()).isEqualTo(EtatPaiement.INCONNU);
        assertThat(p.inconnu().confirme(T0).etat()).isEqualTo(EtatPaiement.CONFIRME);
        assertThat(p.inconnu().echoue().etat()).isEqualTo(EtatPaiement.ECHOUE);
        assertThat(p.confirme(T0).confirmeLe()).isEqualTo(T0);

        assertThatThrownBy(() -> p.confirme(T0).echoue()).isInstanceOf(TransitionInterditeException.class);
        assertThatThrownBy(() -> p.echoue().confirme(T0)).isInstanceOf(TransitionInterditeException.class);
        assertThatThrownBy(() -> p.inconnu().inconnu()).isInstanceOf(TransitionInterditeException.class);
    }

    @Test
    void uneCommandeCouverteParLAvoirEstRegleeSansPrestataire() {
        Commande c = commande(2_000, 5_000);

        Paiement p = Paiement.parAvoir(c, T0);

        assertThat(p.operateur()).isEqualTo(Operateur.AVOIR);
        assertThat(p.etat()).isEqualTo(EtatPaiement.CONFIRME);
        assertThat(p.montant()).isZero();
        assertThatThrownBy(() -> Paiement.initier(c, Operateur.MTN, "677123456", T0))
                .isInstanceOf(TransitionInterditeException.class);
    }

    @Test
    void seulsMtnEtOrangeSontAcceptes() {
        assertThatThrownBy(() -> Paiement.initier(commande(1_000, 0), Operateur.AVOIR, "677123456", T0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void leDebitDoitConcorderEnMontantDeviseEtReference() {
        Paiement p = Paiement.initier(commande(1_000, 0), Operateur.MTN, "677123456", T0);

        assertThat(new ResultatPrestataire(EtatPrestataire.CONFIRME, 1_000L, "xaf", p.cleIdempotence()).concorde(p))
                .isTrue();
        assertThat(new ResultatPrestataire(EtatPrestataire.CONFIRME, 999L, "XAF", p.cleIdempotence()).concorde(p))
                .isFalse();
        assertThat(new ResultatPrestataire(EtatPrestataire.CONFIRME, 1_000L, "EUR", p.cleIdempotence()).concorde(p))
                .isFalse();
        assertThat(new ResultatPrestataire(EtatPrestataire.CONFIRME, 1_000L, "XAF", "autre").concorde(p)).isFalse();
        assertThat(new ResultatPrestataire(EtatPrestataire.CONFIRME, null, null, null).concorde(p)).isFalse();
    }

    @Test
    void leNumeroMobileMoneyEstNormalise() {
        assertThat(NumeroMobileMoney.normaliser("677 12 34 56")).isEqualTo("677123456");
        assertThat(NumeroMobileMoney.normaliser("237677123456")).isEqualTo("677123456");
        assertThat(NumeroMobileMoney.normaliser("00237-677-123-456")).isEqualTo("677123456");
        assertThatThrownBy(() -> NumeroMobileMoney.normaliser("77123456")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> NumeroMobileMoney.normaliser("577123456")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> NumeroMobileMoney.normaliser(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void regleDuDebitTardif() {
        assertThat(RegleDebitTardif.decider(false, true, true)).isEqualTo(RegleDebitTardif.Decision.HONORER);
        assertThat(RegleDebitTardif.decider(true, true, true)).isEqualTo(RegleDebitTardif.Decision.COMPENSER);
        assertThat(RegleDebitTardif.decider(false, false, true)).isEqualTo(RegleDebitTardif.Decision.COMPENSER);
        assertThat(RegleDebitTardif.decider(false, true, false)).isEqualTo(RegleDebitTardif.Decision.COMPENSER);
    }

    @Test
    void unMouvementDAvoirEstSigneParSonMotif() {
        UUID commande = UUID.randomUUID();
        assertThat(MouvementAvoir.debitNonHonore("awa", 500, commande, UUID.randomUUID(), T0).montantSigne())
                .isEqualTo(500);
        assertThat(MouvementAvoir.commande("awa", 500, commande, MotifAvoir.UTILISATION, T0).montantSigne())
                .isEqualTo(-500);
        assertThat(MouvementAvoir.commande("awa", 500, commande, MotifAvoir.RESTITUTION, T0).montantSigne())
                .isEqualTo(500);
        assertThatThrownBy(() -> MouvementAvoir.commande("awa", 500, commande, MotifAvoir.DEBIT_NON_HONORE, T0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MouvementAvoir.commande("awa", 0, commande, MotifAvoir.UTILISATION, T0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void uneFactureEstNumeroteeEtEquilibree() {
        Commande c = commande(10_000, 4_000).payee(T0);
        Paiement p = Paiement.initier(commande(10_000, 4_000), Operateur.MTN, "677123456", T0);

        Facture f = Facture.pour(c, p, Facture.numero(2027, 42), T0);

        assertThat(f.numero()).isEqualTo("FV-2027-000042");
        assertThat(f.montantTotal()).isEqualTo(10_000);
        assertThat(f.avoirUtilise()).isEqualTo(4_000);
        assertThat(f.montantPaye()).isEqualTo(6_000);
    }
}
