package com.yowyob.teachingeducation.acces.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.yowyob.teachingeducation.acces.application.AvoirServiceTest.RegistreMemoire;
import com.yowyob.teachingeducation.acces.application.service.RegistreRevenusService;
import com.yowyob.teachingeducation.acces.domain.Comptes;
import com.yowyob.teachingeducation.acces.domain.Ecriture;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class RegistreRevenusServiceTest {

    private static final Instant T0 = Instant.parse("2027-02-01T10:00:00Z");

    private final RegistreMemoire registre = new RegistreMemoire();
    private final RegistreRevenusService service = new RegistreRevenusService(registre, Clock.fixed(T0, ZoneOffset.UTC));

    @Test
    void unSequestreLibereConstateLePrixLaPartDuVendeurEtLaCommission() {
        // 2500 XAF : commission de 5 % arrondie = 125, part vendeur 2375 (exemple du guide du séquestre).
        service.constaterLiberation("seq1", "org-awa", 2500, 2375, 125).block();
        assertEquals(2375L, service.chiffreAffaires("org-awa", null, null).block());
        assertEquals(125L, service.commissions(null, null).block());
        assertEquals(0L, registre.lignes.stream().mapToLong(Ecriture::montantSigne).sum());
    }

    @Test
    void uneLiberationRejoueeNeCompteQuUneFois() {
        service.constaterLiberation("seq1", "org-awa", 2500, 2375, 125).block();
        service.constaterLiberation("seq1", "org-awa", 2500, 2375, 125).block();
        assertEquals(2375L, service.chiffreAffaires("org-awa", null, null).block());
    }

    @Test
    void unPrixQuiNEstPasLaSommeDesPartsEstRefuse() {
        assertThrows(IllegalArgumentException.class,
                () -> service.constaterLiberation("seq1", "org-awa", 2500, 2375, 124).block());
        assertTrue(registre.lignes.isEmpty());
    }

    @Test
    void sansCommissionIlNYAQueLaPartDuVendeur() {
        service.constaterLiberation("seq2", "org-awa", 1000, 1000, 0).block();
        assertEquals(1000L, service.chiffreAffaires("org-awa", null, null).block());
        assertEquals(0L, service.commissions(null, null).block());
    }

    @Test
    void lesRelevesSeLimitentAuVendeurEtALaPeriode() {
        service.constaterLiberation("seq1", "org-awa", 2500, 2375, 125).block();
        service.constaterLiberation("seq3", "org-paul", 4000, 3800, 200).block();
        assertEquals(2375L, service.chiffreAffaires("org-awa", null, null).block());
        assertEquals(3800L, service.chiffreAffaires("org-paul", null, null).block());
        assertEquals(325L, service.commissions(null, null).block());
        assertEquals(0L, service.chiffreAffaires("org-awa", T0.plusSeconds(1), null).block());
        assertEquals(2375L, service.chiffreAffaires("org-awa", T0, T0.plusSeconds(1)).block());
    }

    @Test
    void uneVenteAnnuleeParEcrituresInversesNEstPlusUnRevenuEtRienNEstEfface() {
        service.constaterLiberation("seq1", "org-awa", 2500, 2375, 125).block();
        int avant = registre.lignes.size();
        service.annulerVente("seq1").block();
        service.annulerVente("seq1").block();
        assertEquals(0L, service.chiffreAffaires("org-awa", null, null).block());
        assertEquals(0L, service.commissions(null, null).block());
        assertEquals(avant * 2, registre.lignes.size());
        assertEquals(0L, registre.solde(Comptes.SEQUESTRE_LIBERE).block());
    }

    @Test
    void annulerUneVenteJamaisLibereeNeFaitRien() {
        service.annulerVente("seq-inconnu").block();
        assertTrue(registre.lignes.isEmpty());
    }
}
