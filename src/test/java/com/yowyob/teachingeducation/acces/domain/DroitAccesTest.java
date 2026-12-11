package com.yowyob.teachingeducation.acces.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DroitAccesTest {

    private static final UUID INST_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID INST_B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final Instant T0 = Instant.parse("2027-02-01T10:00:00Z");

    private DroitAcces achat() {
        return DroitAcces.accorder("alice", TypeCible.UNITE, "u1", null, OrigineDroit.ACHAT, "pay1", T0, null);
    }

    @Test
    void unDroitAccordeEstActif() {
        DroitAcces d = achat();
        assertNotNull(d.id());
        assertEquals(EtatDroit.ACTIF, d.etat());
        assertTrue(d.actifA(T0));
    }

    @Test
    void lesBornesDeLaPeriodeSontInclusives() {
        DroitAcces d = DroitAcces.accorder("a", TypeCible.UNITE, "u", null, OrigineDroit.ACHAT, "r", T0, T0.plusSeconds(60));
        assertFalse(d.actifA(T0.minusSeconds(1)));
        assertTrue(d.actifA(T0));
        assertTrue(d.actifA(T0.plusSeconds(60)));
        assertFalse(d.actifA(T0.plusSeconds(61)));
    }

    @Test
    void revoquerExigeUnMotif() {
        assertThrows(IllegalArgumentException.class, () -> achat().revoquer(" "));
        assertThrows(IllegalArgumentException.class, () -> achat().revoquer(null));
    }

    @Test
    void revoquerRendLeDroitInactifEtGardeLeMotif() {
        DroitAcces r = achat().revoquer("suppression du compte");
        assertEquals(EtatDroit.REVOQUE, r.etat());
        assertEquals("suppression du compte", r.motifRevocation());
        assertFalse(r.actifA(T0));
    }

    @Test
    void revoquerDeuxFoisNeChangeRien() {
        DroitAcces r = achat().revoquer("premier motif");
        assertSame(r, r.revoquer("second motif"));
    }

    @Test
    void unAchatNOuvreJamaisUnContenuCampus() {
        assertThrows(IllegalArgumentException.class, () ->
                DroitAcces.accorder("a", TypeCible.UNITE, "u", INST_A, OrigineDroit.ACHAT, "r", T0, null));
    }

    @Test
    void uneInscriptionOuUneClasseAppartientAUneInstitution() {
        assertThrows(IllegalArgumentException.class, () ->
                DroitAcces.accorder("a", TypeCible.COURS, "c", null, OrigineDroit.INSCRIPTION, "r", T0, null));
        assertThrows(IllegalArgumentException.class, () ->
                DroitAcces.accorder("a", TypeCible.COURS, "c", null, OrigineDroit.CLASSE, "r", T0, null));
    }

    @Test
    void laFinNePeutPasPrecederLeDebut() {
        assertThrows(IllegalArgumentException.class, () ->
                DroitAcces.accorder("a", TypeCible.UNITE, "u", null, OrigineDroit.ACHAT, "r", T0, T0.minusSeconds(1)));
    }

    @Test
    void unDroitSurUnCoursCouvreSesUnites() {
        DroitAcces d = DroitAcces.accorder("a", TypeCible.COURS, "c1", INST_A, OrigineDroit.INSCRIPTION, "r", T0, null);
        assertTrue(d.couvre(new UniteRef("u9", "c1", INST_A, false, null)));
        assertFalse(d.couvre(new UniteRef("u9", "c2", INST_A, false, null)));
    }

    @Test
    void unDroitSurUneUniteNeCouvreQueCetteUnite() {
        DroitAcces d = achat();
        assertTrue(d.couvre(new UniteRef("u1", "c1", null, false, null)));
        assertFalse(d.couvre(new UniteRef("u2", "c1", null, false, null)));
    }

    @Test
    void unDroitSuspenduEstFermePuisRouvert() {
        DroitAcces suspendu = achat().suspendre();
        assertEquals(EtatDroit.SUSPENDU, suspendu.etat());
        assertFalse(suspendu.actifA(T0));
        assertTrue(suspendu.reactiver().actifA(T0));
    }

    @Test
    void unDroitRevoqueNeRevientJamais() {
        DroitAcces revoque = achat().revoquer("motif");
        assertSame(revoque, revoque.suspendre());
        assertSame(revoque, revoque.reactiver());
    }
}
