package com.yowyob.teachingeducation.vente.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Figure 2.11 : états d'une commande, sous-commandes par vendeur, avoir déduit. */
class CommandeTest {

    private static final Instant T0 = Instant.parse("2027-01-10T09:00:00Z");

    private static LigneDevis ligne(String vendeur, long prix, UUID... unites) {
        return new LigneDevis(UUID.randomUUID(), vendeur, 1, Set.of(unites), false, prix, prix, 0, false, "e");
    }

    private static DevisAchat devis(LigneDevis... lignes) {
        return DevisAchat.nouveau("awa", List.of(lignes), T0, Duration.ofMinutes(15));
    }

    @Test
    void uneCommandeFigeLesPrixDuDevisEtDeduitLAvoir() {
        DevisAchat d = devis(ligne("v1", 8_000, UUID.randomUUID()), ligne("v2", 2_000, UUID.randomUUID()));

        Commande c = Commande.depuis(d, 3_000, T0, Duration.ofHours(24));

        assertThat(c.etat()).isEqualTo(EtatCommande.EN_ATTENTE);
        assertThat(c.montantTotal()).isEqualTo(10_000);
        assertThat(c.avoirUtilise()).isEqualTo(3_000);
        assertThat(c.montantAPayer()).isEqualTo(7_000);
        assertThat(c.expireLe()).isEqualTo(T0.plus(Duration.ofHours(24)));
    }

    @Test
    void lAvoirNeDepassePasLeMontant() {
        Commande c = Commande.depuis(devis(ligne("v1", 2_000, UUID.randomUUID())), 50_000, T0, Duration.ofHours(24));

        assertThat(c.avoirUtilise()).isEqualTo(2_000);
        assertThat(c.montantAPayer()).isZero();
    }

    @Test
    void uneSousCommandeParVendeur() {
        DevisAchat d = devis(ligne("v1", 8_000, UUID.randomUUID()), ligne("v2", 2_000, UUID.randomUUID()),
                ligne("v1", 500, UUID.randomUUID()));

        List<SousCommande> sous = Commande.depuis(d, 0, T0, Duration.ofHours(24)).sousCommandes();

        assertThat(sous).extracting(SousCommande::vendeurId).containsExactly("v1", "v2");
        assertThat(sous).extracting(SousCommande::montant).containsExactly(8_500L, 2_000L);
    }

    @Test
    void lesTransitionsSuiventLeDiagramme() {
        Commande c = Commande.depuis(devis(ligne("v1", 1_000, UUID.randomUUID())), 0, T0, Duration.ofHours(24));

        assertThat(c.payee(T0).etat()).isEqualTo(EtatCommande.PAYEE);
        assertThat(c.echouee(T0).etat()).isEqualTo(EtatCommande.ECHOUEE);
        Commande expiree = c.expiree();
        assertThat(expiree.etat()).isEqualTo(EtatCommande.EXPIREE);
        // Confirmation tardive : honorée ou compensée.
        assertThat(expiree.payee(T0).etat()).isEqualTo(EtatCommande.PAYEE);
        assertThat(expiree.compensee(T0).etat()).isEqualTo(EtatCommande.COMPENSEE);

        assertThatThrownBy(() -> c.payee(T0).echouee(T0)).isInstanceOf(TransitionInterditeException.class);
        assertThatThrownBy(() -> c.payee(T0).expiree()).isInstanceOf(TransitionInterditeException.class);
        assertThatThrownBy(() -> c.payee(T0).compensee(T0)).isInstanceOf(TransitionInterditeException.class);
    }

    @Test
    void uneCommandeEnAttenteEstPerimeeApres24Heures() {
        Commande c = Commande.depuis(devis(ligne("v1", 1_000, UUID.randomUUID())), 0, T0, Duration.ofHours(24));

        assertThat(c.estPerimee(T0.plus(Duration.ofHours(23)))).isFalse();
        assertThat(c.estPerimee(T0.plus(Duration.ofHours(24)))).isTrue();
        assertThat(c.payee(T0).estPerimee(T0.plus(Duration.ofDays(3)))).isFalse();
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
