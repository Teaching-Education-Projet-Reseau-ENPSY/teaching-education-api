package com.yowyob.teachingeducation.vente.adapter.out.kernel;

import static org.assertj.core.api.Assertions.assertThat;

import com.yowyob.teachingeducation.kernel.KernelApiException;
import com.yowyob.teachingeducation.vente.VenteProperties;
import com.yowyob.teachingeducation.vente.application.port.out.PrestatairePaiementPort.EchecPrestataire;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import com.yowyob.teachingeducation.vente.domain.Sequestre;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Traduction des réponses du Kernel : rien n'est supposé, tout ce qui n'est pas configuré est inconnu. */
class PaiementKernelTest {

    private static VenteProperties proprietes(List<String> tenu, List<String> libere, List<String> codeRefuse,
            List<String> solde) {
        return new VenteProperties(Duration.ofMinutes(15), Duration.ofHours(24), Duration.ofMinutes(2),
                Duration.ofMinutes(5), VenteProperties.ModePaiement.KERNEL, "w-plateforme",
                new VenteProperties.CompteService("https://auth.exemple/oauth2/token", "client", "secret"), null,
                tenu, null, libere, null, codeRefuse, solde, false);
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
        assertThat(k.traduire("REFUNDED")).isEqualTo(Sequestre.Statut.INCONNU);
    }

    @Test
    void uneCreationOuUneLiberationAccepteesValentParElles() {
        PaiementKernel k = kernel(proprietes(null, null, null, null));

        Sequestre cree = k.sequestre(Map.of("id", "e1", "status", "WHATEVER", "amount", "2500"), Sequestre.Statut.TENU);

        assertThat(cree.statut()).isEqualTo(Sequestre.Statut.TENU);
        assertThat(cree.montant()).isEqualTo(2_500);
    }

    @Test
    void lesErreursSontDecideesParLeStatutHttpEtLErrorCode() {
        PaiementKernel k = kernel(proprietes(null, null, List.of("INVALID_CHALLENGE_CODE"), List.of("INSUFFICIENT_FUNDS")));

        EchecPrestataire code = k.echec(new KernelApiException(400, "x", "INVALID_CHALLENGE_CODE", null));
        EchecPrestataire solde = k.echec(new KernelApiException(422, "x", "insufficient_funds", null));
        EchecPrestataire inconnu = k.echec(new KernelApiException(400, "Insufficient balance", "AUTRE", null));
        EchecPrestataire perdu = k.echec(new KernelApiException(504, "x", null, null));
        EchecPrestataire trop = k.echec(new KernelApiException(429, "x", null, null));

        assertThat(code.certain()).isTrue();
        assertThat(code.raison()).isEqualTo(Paiement.CODE_REFUSE);
        assertThat(solde.raison()).isEqualTo(Paiement.SOLDE_INSUFFISANT);
        // Le message n'est pas lu : seul l'errorCode décide.
        assertThat(inconnu.raison()).isEqualTo(Paiement.REFUSE);
        assertThat(perdu.certain()).isFalse();
        assertThat(perdu.raison()).isNull();
        assertThat(trop.certain()).isFalse();
    }

    @Test
    void laVenteEstDesactiveeSiUnElementManque() {
        VenteProperties sansPortefeuille = new VenteProperties(Duration.ofMinutes(15), Duration.ofHours(24),
                Duration.ofMinutes(2), Duration.ofMinutes(5), VenteProperties.ModePaiement.KERNEL, " ",
                new VenteProperties.CompteService("u", "i", "s"), null, null, null, null, null, null, null, false);
        VenteProperties sansCompte = new VenteProperties(Duration.ofMinutes(15), Duration.ofHours(24),
                Duration.ofMinutes(2), Duration.ofMinutes(5), VenteProperties.ModePaiement.KERNEL, "w",
                new VenteProperties.CompteService("u", "i", null), null, null, null, null, null, null, null, false);

        assertThat(sansPortefeuille.venteActive()).isFalse();
        assertThat(sansCompte.venteActive()).isFalse();
        assertThat(proprietes(null, null, null, null).venteActive()).isTrue();
        assertThat(new VenteProperties.CompteService("u", "i", "tres-secret").toString().contains("tres-secret"))
                .isFalse();
    }
}
