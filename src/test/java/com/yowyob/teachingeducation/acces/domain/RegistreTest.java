package com.yowyob.teachingeducation.acces.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RegistreTest {

    private static final Instant T0 = Instant.parse("2027-02-01T10:00:00Z");

    private static long somme(EvenementComptable e, String compte) {
        return e.ecritures().stream().filter(x -> x.compte().equals(compte)).mapToLong(Ecriture::montantSigne).sum();
    }

    @Test
    void unCreditDAvoirEstEquilibre() {
        EvenementComptable e = EvenementComptable.creditAvoir("avoir-credit:p1", "alice", 5000, T0);
        assertEquals(5000L, somme(e, Comptes.avoir("alice")));
        assertEquals(-5000L, somme(e, Comptes.ENCAISSEMENT));
    }

    @Test
    void unUsageDAvoirDiminueLAvoir() {
        EvenementComptable e = EvenementComptable.usageAvoir("avoir-debit:p2", "alice", 3000, T0);
        assertEquals(-3000L, somme(e, Comptes.avoir("alice")));
        assertEquals(3000L, somme(e, Comptes.VENTES_A_REPARTIR));
    }

    @Test
    void unEvenementDesequilibreNExistePas() {
        Ecriture a = new Ecriture(UUID.randomUUID(), "k", 1, "A", Sens.DEBIT, 100, T0, null);
        Ecriture b = new Ecriture(UUID.randomUUID(), "k", 2, "B", Sens.CREDIT, 99, T0, null);
        assertThrows(IllegalArgumentException.class, () -> new EvenementComptable("k", List.of(a, b)));
    }

    @Test
    void uneEcritureNulleOuNegativeEstRefusee() {
        assertThrows(IllegalArgumentException.class,
                () -> new Ecriture(UUID.randomUUID(), "k", 1, "A", Sens.DEBIT, 0, T0, null));
        assertThrows(IllegalArgumentException.class,
                () -> new Ecriture(UUID.randomUUID(), "k", 1, "A", Sens.DEBIT, -5, T0, null));
    }

    @Test
    void uneCorrectionEstUneEcritureInverseQuiAnnuleLeSolde() {
        EvenementComptable e = EvenementComptable.creditAvoir("avoir-credit:p1", "alice", 5000, T0);
        EvenementComptable inverse = e.inverse("correction:p1", T0.plusSeconds(60));
        assertEquals(-5000L, somme(inverse, Comptes.avoir("alice")));
        assertTrue(inverse.ecritures().stream().allMatch(x -> x.inverseDe() != null));
        assertEquals(0L, somme(e, Comptes.avoir("alice")) + somme(inverse, Comptes.avoir("alice")));
    }

    @Test
    void lExemple43ConserveLesFlux() {
        // M = 15000, f = 300, C = 4410, parts partenaires = 2058, Nv = 8232, pas d'avoir : somme = 15000.
        assertTrue(ConservationFlux.verifier(15000, 300, 4410, 2058, 8232, 0));
    }

    @Test
    void unFrancQuiDisparaitEstDetecte() {
        assertFalse(ConservationFlux.verifier(15000, 300, 4410, 2058, 8231, 0));
        assertFalse(ConservationFlux.verifier(15000, 300, 4410, 2058, 8233, 0));
        assertFalse(ConservationFlux.verifier(100, -1, 101, 0, 0, 0));
    }

    @Test
    void unPaiementConvertiEnAvoirConserveLesFlux() {
        assertTrue(ConservationFlux.verifier(5000, 0, 0, 0, 0, 5000));
    }

    @Test
    void unNomDeCompteAvoirExigeUnApprenant() {
        assertThrows(IllegalArgumentException.class, () -> Comptes.avoir(" "));
    }

    @Test
    void uneVenteLibereeRepartitLePrixEntreLeVendeurEtLaPlateforme() {
        EvenementComptable e = EvenementComptable.venteLiberee("vente-liberee:s1", "org-awa", 2375, 125, T0);
        assertEquals(-2500L, somme(e, Comptes.SEQUESTRE_LIBERE));
        assertEquals(2375L, somme(e, Comptes.revenuVendeur("org-awa")));
        assertEquals(125L, somme(e, Comptes.COMMISSION_PLATEFORME));
        assertTrue(ConservationFlux.verifier(2500, 0, 125, 0, 2375, 0));
    }

    @Test
    void uneVenteSansCommissionNAQueDeuxLignes() {
        assertEquals(2, EvenementComptable.venteLiberee("k", "org", 1000, 0, T0).ecritures().size());
    }

    @Test
    void desPartsInvalidesSontRefusees() {
        assertThrows(IllegalArgumentException.class, () -> EvenementComptable.venteLiberee("k", "org", 0, 100, T0));
        assertThrows(IllegalArgumentException.class, () -> EvenementComptable.venteLiberee("k", "org", 100, -1, T0));
    }

    @Test
    void laRestitutionDUnAvoirEstLeContraireDeSonUsage() {
        EvenementComptable usage = EvenementComptable.usageAvoir("u", "alice", 3000, T0);
        EvenementComptable retour = EvenementComptable.restitutionAvoir("r", "alice", 3000, T0);
        assertEquals(somme(usage, Comptes.avoir("alice")), -somme(retour, Comptes.avoir("alice")));
        assertEquals(3000L, somme(retour, Comptes.avoir("alice")));
    }
}
