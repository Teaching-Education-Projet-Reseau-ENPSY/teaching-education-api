package com.yowyob.teachingeducation.acces.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class PolitiqueLectureTest {

    private static final Instant MAINTENANT = Instant.parse("2027-02-01T10:00:00Z");
    private static final Instant AVANT = MAINTENANT.minusSeconds(60);

    private final UniteRef unitePublique = new UniteRef("u1", "c1", null);
    private final UniteRef uniteCampusA = new UniteRef("u2", "c2", "instA");
    private final ContexteUtilisateur alice = new ContexteUtilisateur("alice", null);
    private final ContexteUtilisateur etudiantA = new ContexteUtilisateur("etudA", "instA");
    private final ContexteUtilisateur etudiantB = new ContexteUtilisateur("etudB", "instB");

    private DroitAcces achat() {
        return DroitAcces.accorder("alice", TypeCible.UNITE, "u1", null, OrigineDroit.ACHAT, "pay1", AVANT, null);
    }

    private DroitAcces inscriptionA() {
        return DroitAcces.accorder("etudA", TypeCible.COURS, "c2", "instA", OrigineDroit.INSCRIPTION, "ins1", AVANT, null);
    }

    private DecisionLecture evaluer(boolean actif, ContexteUtilisateur ctx, UniteRef u, List<DroitAcces> d, PhaseCampus p) {
        return PolitiqueLecture.evaluer(actif, ctx, u, d, p, MAINTENANT);
    }

    @Test
    void unCompteNonActifEstRefuse() {
        assertEquals(MotifRefus.COMPTE_NON_ACTIF, evaluer(false, alice, unitePublique, List.of(achat()), null).motif());
    }

    @Test
    void sansDroitLaLectureEstRefusee() {
        assertEquals(MotifRefus.AUCUN_DROIT_ACTIF, evaluer(true, alice, unitePublique, List.of(), null).motif());
    }

    @Test
    void unAchatActifOuvreLaLecture() {
        assertTrue(evaluer(true, alice, unitePublique, List.of(achat()), null).autorisee());
    }

    @Test
    void unDroitRevoqueOuvreRien() {
        assertEquals(MotifRefus.AUCUN_DROIT_ACTIF,
                evaluer(true, alice, unitePublique, List.of(achat().revoquer("motif")), null).motif());
    }

    @Test
    void unDroitPasEncoreCommenceOuExpireOuvreRien() {
        DroitAcces futur = DroitAcces.accorder("alice", TypeCible.UNITE, "u1", null, OrigineDroit.ACHAT, "p2", MAINTENANT.plusSeconds(60), null);
        DroitAcces expire = DroitAcces.accorder("alice", TypeCible.UNITE, "u1", null, OrigineDroit.ACHAT, "p3", MAINTENANT.minusSeconds(120), MAINTENANT.minusSeconds(60));
        assertFalse(evaluer(true, alice, unitePublique, List.of(futur), null).autorisee());
        assertFalse(evaluer(true, alice, unitePublique, List.of(expire), null).autorisee());
    }

    @Test
    void laLectureCampusDependDeLaPhaseDeLAbonnement() {
        for (PhaseCampus phase : PhaseCampus.values()) {
            DecisionLecture d = evaluer(true, etudiantA, uniteCampusA, List.of(inscriptionA()), phase);
            boolean attendu = phase == PhaseCampus.ACTIF || phase == PhaseCampus.LECTURE_SEULE;
            assertEquals(attendu, d.autorisee(), "phase " + phase);
            if (!attendu) {
                assertEquals(MotifRefus.CAMPUS_NON_LISIBLE, d.motif(), "phase " + phase);
            }
        }
    }

    @Test
    void uneAutreInstitutionEstRefusee() {
        DroitAcces inscriptionB = DroitAcces.accorder("etudB", TypeCible.COURS, "c2", "instB", OrigineDroit.INSCRIPTION, "ins2", AVANT, null);
        assertEquals(MotifRefus.ISOLATION_INSTITUTION,
                evaluer(true, etudiantB, uniteCampusA, List.of(inscriptionB), PhaseCampus.ACTIF).motif());
    }

    @Test
    void leDroitDUnAutreUtilisateurEstIgnore() {
        assertEquals(MotifRefus.AUCUN_DROIT_ACTIF,
                evaluer(true, etudiantB, uniteCampusA, List.of(inscriptionA()), PhaseCampus.ACTIF).motif());
    }

    @Test
    void unDroitPublicNOuvreJamaisUnContenuCampus() {
        DroitAcces coFormateurPublic = DroitAcces.accorder("etudA", TypeCible.UNITE, "u2", null, OrigineDroit.CO_FORMATEUR, "att1", AVANT, null);
        assertEquals(MotifRefus.ISOLATION_INSTITUTION,
                evaluer(true, etudiantA, uniteCampusA, List.of(coFormateurPublic), PhaseCampus.ACTIF).motif());
    }

    /** Propriété : aucune lecture d'un contenu campus n'est jamais accordée hors de son institution ou hors phase. */
    @Test
    void proprieteIsolationSurTiragesAleatoires() {
        Random hasard = new Random(42);
        String[] institutions = {"instA", "instB", null};
        for (int i = 0; i < 5000; i++) {
            String institutionUnite = institutions[hasard.nextInt(3)];
            UniteRef unite = new UniteRef("u", "c", institutionUnite);
            String institutionContexte = institutions[hasard.nextInt(3)];
            ContexteUtilisateur ctx = new ContexteUtilisateur("x", institutionContexte);

            List<DroitAcces> droits = new ArrayList<>();
            for (int k = hasard.nextInt(4); k > 0; k--) {
                String institutionDroit = institutions[hasard.nextInt(3)];
                OrigineDroit origine = institutionDroit == null
                        ? (hasard.nextBoolean() ? OrigineDroit.ACHAT : OrigineDroit.CO_FORMATEUR)
                        : (hasard.nextBoolean() ? OrigineDroit.INSCRIPTION : OrigineDroit.CLASSE);
                DroitAcces d = DroitAcces.accorder("x", hasard.nextBoolean() ? TypeCible.UNITE : TypeCible.COURS,
                        hasard.nextBoolean() ? "u" : "c", institutionDroit, origine, "ref" + k, AVANT, null);
                droits.add(hasard.nextInt(5) == 0 ? d.revoquer("motif") : d);
            }
            PhaseCampus phase = hasard.nextBoolean() ? PhaseCampus.values()[hasard.nextInt(5)] : null;

            DecisionLecture d = PolitiqueLecture.evaluer(hasard.nextInt(10) != 0, ctx, unite, droits, phase, MAINTENANT);
            if (d.autorisee() && unite.estCampus()) {
                assertEquals(institutionUnite, institutionContexte, "fuite d'isolation");
                assertTrue(phase != null && phase.lectureOuverteAuxMembres(), "lecture hors phase");
            }
        }
    }
}
