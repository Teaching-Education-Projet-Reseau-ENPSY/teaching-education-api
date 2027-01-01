package com.yowyob.teachingeducation.vente.adapter.out.kernel;

import static org.assertj.core.api.Assertions.assertThat;

import com.yowyob.teachingeducation.kernel.KernelApiException;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.kernel.PaymentKernelClient;
import com.yowyob.teachingeducation.vente.domain.DefiPaiement;
import com.yowyob.teachingeducation.vente.domain.VenteFixtures;
import com.yowyob.teachingeducation.vente.VenteProperties;
import com.yowyob.teachingeducation.vente.application.port.out.PrestatairePaiementPort.EchecPrestataire;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import com.yowyob.teachingeducation.vente.domain.Sequestre;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

/** Traduction des réponses du Kernel : rien n'est supposé, tout ce qui n'est pas configuré est inconnu. */
class PaiementKernelTest {

    private static VenteProperties proprietes(List<String> tenu, List<String> libere, List<String> codeRefuse,
            List<String> solde) {
        return proprietes(tenu, libere, List.of("REFUNDED"), codeRefuse, solde);
    }

    private static VenteProperties proprietes(List<String> tenu, List<String> libere, List<String> rembourse,
            List<String> codeRefuse, List<String> solde) {
        return new VenteProperties(Duration.ofMinutes(15), Duration.ofHours(24), Duration.ofMinutes(5),
                Duration.ofMinutes(2), VenteProperties.ModePaiement.KERNEL, "w-plateforme",
                new VenteProperties.CompteService("https://auth.exemple/oauth2/token", "client", "secret"), null,
                tenu, null, libere, rembourse, codeRefuse, solde, false);
    }

    /** Client du Kernel qui renvoie une réponse fixe à tout POST. */
    private static PaymentKernelClient repondant(Map<String, Object> reponse) {
        return new PaymentKernelClient(null) {
            @Override
            @SuppressWarnings("unchecked")
            public <T> Mono<T> post(String chemin, Object corps, Class<T> type, KernelAppel appel) {
                return Mono.just((T) reponse);
            }
        };
    }

    private static PaiementKernel kernel(VenteProperties p) {
        return new PaiementKernel(null, new CompteServiceKernel(p, null, java.time.Clock.systemUTC()), p);
    }

    @Test
    void sansNomsConfiguresToutEtatReluEstInconnu() {
        PaiementKernel k = kernel(proprietes(null, null, null, null));

        assertThat(k.traduire("HELD")).isEqualTo(Sequestre.Statut.INCONNU);
        assertThat(k.traduire(null)).isEqualTo(Sequestre.Statut.INCONNU);
        assertThat(k.sequestre(Map.of("id", "e1", "status", "RELEASED", "amount", 2500), null).statut())
                .isEqualTo(Sequestre.Statut.INCONNU);
    }

    @Test
    void lesNomsConfiguresSontTraduitsSansTenirCompteDeLaCasse() {
        PaiementKernel k = kernel(proprietes(List.of("held"), List.of("RELEASED"), null, null));

        assertThat(k.traduire("HELD")).isEqualTo(Sequestre.Statut.TENU);
        assertThat(k.traduire(" released ")).isEqualTo(Sequestre.Statut.LIBERE);
        assertThat(k.traduire("FROZEN")).isEqualTo(Sequestre.Statut.INCONNU);
        assertThat(k.traduire("REFUNDED")).isEqualTo(Sequestre.Statut.REMBOURSE);
    }

    @Test
    void uneCreationOuUneLiberationAccepteesValentParElles() {
        PaiementKernel k = kernel(proprietes(null, null, null, null));

        Sequestre cree = k.sequestre(Map.of("id", "e1", "status", "WHATEVER", "amount", "2500"), Sequestre.Statut.TENU);

        assertThat(cree.statut()).isEqualTo(Sequestre.Statut.TENU);
        assertThat(cree.montant()).isEqualTo(2_500L);
    }

    @Test
    void lesPartsDuSequestreSontLuesPourEtreComparees() {
        PaiementKernel k = kernel(proprietes(List.of("HELD"), null, null, null));

        Sequestre relu = k.sequestre(Map.of("id", "e1", "status", "HELD", "amount", 1_000, "shares", List.of(
                Map.of("role", "MERCHANT", "walletId", "w-v", "amount", 900),
                Map.of("role", "PLATFORM", "walletId", "w-p", "amount", 100))), null);
        Sequestre sansParts = k.sequestre(Map.of("id", "e2", "status", "HELD"), null);

        assertThat(relu.partVendeur()).isEqualTo(900L);
        assertThat(relu.partPlateforme()).isEqualTo(100L);
        assertThat(sansParts.montant()).isNull();
        assertThat(sansParts.partVendeur()).isNull();
    }

    @Test
    void leCodePreviewNeSortJamaisEnModeKernel() {
        VenteProperties p = proprietes(null, null, null, null);
        PaiementKernel k = new PaiementKernel(repondant(Map.of("challengeToken", "defi-1", "expiresInSeconds", 300,
                "codePreview", "123456")), new CompteServiceKernel(p, null, java.time.Clock.systemUTC()), p);

        DefiPaiement defi = k.demanderCode(VenteFixtures.paiementPrepare(), "jeton").block();

        assertThat(defi.jeton()).isEqualTo("defi-1");
        assertThat(defi.apercuCode()).isNull();
    }

    @Test
    void lesErreursSontDecideesParLeStatutHttpEtLErrorCode() {
        PaiementKernel k = kernel(proprietes(null, null, List.of("INVALID_CHALLENGE_CODE"), List.of("INSUFFICIENT_FUNDS")));

        EchecPrestataire code = k.echec(new KernelApiException(400, "x", "INVALID_CHALLENGE_CODE", null));
        EchecPrestataire solde = k.echec(new KernelApiException(422, "x", "insufficient_funds", null));
        EchecPrestataire inconnu = k.echec(new KernelApiException(400, "Insufficient balance", "AUTRE", null));
        EchecPrestataire perdu = k.echec(new KernelApiException(504, "x", null, null));
        EchecPrestataire trop = k.echec(new KernelApiException(429, "x", null, null));
        EchecPrestataire conflit = k.echec(new KernelApiException(409, "x", "ESCROW_EXISTS", null));

        assertThat(code.certain()).isTrue();
        assertThat(code.raison()).isEqualTo(Paiement.CODE_REFUSE);
        assertThat(solde.raison()).isEqualTo(Paiement.SOLDE_INSUFFISANT);
        // Le message n'est pas lu : seul l'errorCode décide.
        assertThat(inconnu.raison()).isEqualTo(Paiement.REFUSE);
        assertThat(perdu.certain()).isFalse();
        assertThat(perdu.raison()).isNull();
        assertThat(trop.certain()).isFalse();
        // Un 409 n'est pas un refus certain : un séquestre existe peut-être déjà pour la commande.
        assertThat(conflit.certain()).isFalse();
        assertThat(conflit.raison()).isNull();
    }

    @Test
    void laVenteEstDesactiveeSiUnElementManque() {
        List<String> h = List.of("HELD");
        VenteProperties sansPortefeuille = new VenteProperties(Duration.ofMinutes(15), Duration.ofHours(24),
                Duration.ofMinutes(5), Duration.ofMinutes(2), VenteProperties.ModePaiement.KERNEL, " ",
                new VenteProperties.CompteService("u", "i", "s"), null, h, null, h, h, null, null, false);
        VenteProperties sansCompte = new VenteProperties(Duration.ofMinutes(15), Duration.ofHours(24),
                Duration.ofMinutes(5), Duration.ofMinutes(2), VenteProperties.ModePaiement.KERNEL, "w",
                new VenteProperties.CompteService("u", "i", null), null, h, null, h, h, null, null, false);
        VenteProperties jetonDeDepannage = new VenteProperties(Duration.ofMinutes(15), Duration.ofHours(24),
                Duration.ofMinutes(5), Duration.ofMinutes(2), VenteProperties.ModePaiement.KERNEL, "w",
                null, "jeton-tres-secret", h, null, h, h, null, null, false);

        assertThat(sansPortefeuille.venteActive()).isFalse();
        assertThat(sansCompte.venteActive()).isFalse();
        // Noms d'état tenu, libéré et remboursé obligatoires en mode KERNEL.
        assertThat(proprietes(null, List.of("RELEASED"), null, null).venteActive()).isFalse();
        assertThat(proprietes(h, null, null, null).venteActive()).isFalse();
        assertThat(proprietes(h, List.of("RELEASED"), List.of(), null, null).venteActive()).isFalse();
        assertThat(proprietes(h, List.of("RELEASED"), null, null).venteActive()).isTrue();
        assertThat(jetonDeDepannage.venteActive()).isTrue();
        assertThat(new VenteProperties.CompteService("u", "i", "tres-secret").toString().contains("tres-secret"))
                .isFalse();
        assertThat(jetonDeDepannage.toString().contains("jeton-tres-secret")).isFalse();
    }
}
