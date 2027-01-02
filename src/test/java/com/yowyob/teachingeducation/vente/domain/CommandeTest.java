package com.yowyob.teachingeducation.vente.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Figure 2.11 avec le séquestre : états d'une commande, un seul vendeur, recouvrement de deux achats. */
class CommandeTest {

    private static final Instant T0 = Instant.parse("2027-01-10T09:00:00Z");

    private static LigneDevis ligne(String vendeur, long prix, UUID... unites) {
        return ligne(UUID.randomUUID(), vendeur, prix, false, unites);
    }

    private static LigneDevis ligne(UUID cours, String vendeur, long prix, boolean complet, UUID... unites) {
        return new LigneDevis(cours, vendeur, 1, Set.of(unites), complet, prix, prix, 0, false, "e");
    }

    private static DevisAchat devis(LigneDevis... lignes) {
        return DevisAchat.nouveau("awa", List.of(lignes), T0, Duration.ofMinutes(15));
    }

    private static Commande commande(LigneDevis... lignes) {
        return Commande.depuis(devis(lignes), T0, Duration.ofHours(24));
    }

    @Test
    void uneCommandeFigeLesPrixDuDevisSansAvoir() {
        Commande c = commande(ligne("v1", 8_000, UUID.randomUUID()), ligne("v1", 2_000, UUID.randomUUID()));

        assertThat(c.etat()).isEqualTo(EtatCommande.EN_ATTENTE);
        assertThat(c.montantTotal()).isEqualTo(10_000);
        assertThat(c.avoirUtilise()).isZero();
        assertThat(c.montantAPayer()).isEqualTo(10_000);
        assertThat(c.vendeurId()).isEqualTo("v1");
        assertThat(c.expireLe()).isEqualTo(T0.plus(Duration.ofHours(24)));
        assertThat(c.sousCommandes()).hasSize(1);
        assertThat(c.sousCommandes().get(0).montant()).isEqualTo(10_000L);
    }

    @Test
    void unPanierNePorteQuUnSeulVendeur() {
        String code = null;
        try {
            devis(ligne("v1", 8_000, UUID.randomUUID()), ligne("v2", 2_000, UUID.randomUUID()));
        } catch (PanierInvalideException e) {
            code = e.code();
        }
        assertThat(code).isEqualTo(PanierInvalideException.PLUSIEURS_VENDEURS);
    }

    @Test
    void lesTransitionsSuiventLeDiagramme() {
        Commande c = commande(ligne("v1", 1_000, UUID.randomUUID()));

        Commande enPaiement = c.enPaiement();
        assertThat(enPaiement.etat()).isEqualTo(EtatCommande.PAIEMENT_EN_COURS);
        assertThat(enPaiement.redevientPayable().etat()).isEqualTo(EtatCommande.EN_ATTENTE);
        Commande payee = enPaiement.payee(T0);
        assertThat(payee.etat()).isEqualTo(EtatCommande.PAYEE);
        assertThat(payee.remboursee(T0).etat()).isEqualTo(EtatCommande.REMBOURSEE);
        assertThat(c.expiree().etat()).isEqualTo(EtatCommande.EXPIREE);

        // Une seule tentative à la fois ; pas de paiement sans tentative ; pas d'expiration en cours de paiement.
        assertThatThrownBy(enPaiement::enPaiement).isInstanceOf(TransitionInterditeException.class);
        assertThatThrownBy(() -> c.payee(T0)).isInstanceOf(TransitionInterditeException.class);
        assertThatThrownBy(enPaiement::expiree).isInstanceOf(TransitionInterditeException.class);
        assertThatThrownBy(() -> c.remboursee(T0)).isInstanceOf(TransitionInterditeException.class);
        assertThatThrownBy(payee::expiree).isInstanceOf(TransitionInterditeException.class);
    }

    @Test
    void uneCommandeGratuiteEstPayeeSansSequestre() {
        Commande gratuite = commande(ligne("v1", 0, UUID.randomUUID()));

        assertThat(gratuite.payeeSansSequestre(T0).etat()).isEqualTo(EtatCommande.PAYEE);
        assertThatThrownBy(() -> commande(ligne("v1", 500, UUID.randomUUID())).payeeSansSequestre(T0))
                .isInstanceOf(TransitionInterditeException.class);
    }

    @Test
    void uneCommandeEnAttenteEstPerimeeApres24Heures() {
        Commande c = commande(ligne("v1", 1_000, UUID.randomUUID()));

        assertThat(c.estPerimee(T0.plus(Duration.ofHours(23)))).isFalse();
        assertThat(c.estPayable(T0.plus(Duration.ofHours(23)))).isTrue();
        assertThat(c.estPerimee(T0.plus(Duration.ofHours(24)))).isTrue();
        assertThat(c.estPayable(T0.plus(Duration.ofHours(24)))).isFalse();
        assertThat(c.enPaiement().estPerimee(T0.plus(Duration.ofDays(3)))).isFalse();
    }

    @Test
    void deuxAchatsSeRecouvrentParUneUniteCommuneOuLeCoursComplet() {
        UUID cours = UUID.randomUUID();
        UUID u1 = UUID.randomUUID();
        UUID u2 = UUID.randomUUID();
        Commande premiere = commande(ligne(cours, "v1", 1_000, false, u1));
        Commande memeUnite = commande(ligne(cours, "v1", 1_000, false, u1, u2));
        Commande autreUnite = commande(ligne(cours, "v1", 1_000, false, u2));
        Commande coursComplet = commande(ligne(cours, "v1", 3_000, true, u2));
        Commande autreCours = commande(ligne(UUID.randomUUID(), "v1", 1_000, false, u1));

        assertThat(memeUnite.recouvre(premiere)).isTrue();
        assertThat(autreUnite.recouvre(premiere)).isFalse();
        assertThat(premiere.recouvre(coursComplet)).isTrue();
        assertThat(autreCours.recouvre(premiere)).isFalse();
        assertThat(premiere.recouvre(premiere)).isFalse();
    }

    @Test
    void unDevisExpireApres15Minutes() {
        DevisAchat d = devis(ligne("v1", 1_000, UUID.randomUUID()));

        assertThat(d.estExpire(T0.plus(Duration.ofMinutes(14)))).isFalse();
        assertThat(d.estExpire(T0.plus(Duration.ofMinutes(15)))).isTrue();
    }

    @Test
    void unDevisNeContientPasDeuxFoisLeMemeCours() {
        LigneDevis l = ligne("v1", 1_000, UUID.randomUUID());
        assertThatThrownBy(() -> devis(l, l)).isInstanceOf(IllegalArgumentException.class);
    }
}
