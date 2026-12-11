package com.yowyob.teachingeducation.evaluation.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Jeux de vérification des moyennes, validations d'UE et crédits (modele-mathematique.pdf, ch. 6).
 */
class CalculateurMoyennesTest {

    private static final UUID INST = UUID.randomUUID();
    private static final UUID PROG = UUID.randomUUID();
    private static final UUID SEM = UUID.randomUUID();
    private static final Instant T0 = Instant.parse("2026-12-09T10:00:00Z");

    @Test
    void reproduitExactementLExemple63DuModeleMathematique() {
        UUID ue1Id = UUID.randomUUID();
        UUID ue2Id = UUID.randomUUID();
        UUID m1Id = UUID.randomUUID();
        UUID m2Id = UUID.randomUUID();
        UUID m3Id = UUID.randomUUID();
        UUID m4Id = UUID.randomUUID();

        StructureSemestre structure = new StructureSemestre(INST, PROG, SEM, "Semestre 1", true, T0, List.of(
                new StructureSemestre.UniteEnseignement(ue1Id, "UE1", "Fondamentaux", 6, List.of(
                        new StructureSemestre.MatiereAcademique(m1Id, "M1", "Algo", new BigDecimal("2")),
                        new StructureSemestre.MatiereAcademique(m2Id, "M2", "Réseaux", new BigDecimal("1")))),
                new StructureSemestre.UniteEnseignement(ue2Id, "UE2", "Systèmes", 4, List.of(
                        new StructureSemestre.MatiereAcademique(m3Id, "M3", "OS", new BigDecimal("1")),
                        new StructureSemestre.MatiereAcademique(m4Id, "M4", "BD", new BigDecimal("1"))))));

        Evaluation ccM1 = eval(ue1Id, m1Id, "CC", Evaluation.TypeEvaluation.CONTROLE_CONTINU, "20", "1", null);
        Evaluation exM1 = eval(ue1Id, m1Id, "Examen", Evaluation.TypeEvaluation.EXAMEN, "20", "2", null);

        Evaluation ccM2 = eval(ue1Id, m2Id, "CC", Evaluation.TypeEvaluation.CONTROLE_CONTINU, "20", "1", null);
        Evaluation exM2 = eval(ue1Id, m2Id, "Examen", Evaluation.TypeEvaluation.EXAMEN, "20", "2", null);
        Evaluation rtM2 = eval(ue1Id, m2Id, "Rattrapage", Evaluation.TypeEvaluation.RATTRAPAGE, "20", "2", exM2.id());

        Evaluation ccM3 = eval(ue2Id, m3Id, "CC", Evaluation.TypeEvaluation.CONTROLE_CONTINU, "20", "1", null);
        Evaluation exM3 = eval(ue2Id, m3Id, "Examen", Evaluation.TypeEvaluation.EXAMEN, "20", "2", null);

        Evaluation ccM4 = eval(ue2Id, m4Id, "CC", Evaluation.TypeEvaluation.CONTROLE_CONTINU, "20", "1", null);
        Evaluation exM4 = eval(ue2Id, m4Id, "Examen", Evaluation.TypeEvaluation.EXAMEN, "20", "2", null);

        List<Evaluation> evals = List.of(ccM1, exM1, ccM2, exM2, rtM2, ccM3, exM3, ccM4, exM4);
        List<Note> notes = List.of(
                notePubliee(ccM1, "12"),
                notePubliee(exM1, "14"),
                notePubliee(ccM2, "8"),
                notePubliee(exM2, "9"),
                notePubliee(rtM2, "11"),
                notePubliee(ccM3, "7"),
                notePubliee(exM3, "9"),
                notePubliee(ccM4, "11"),
                notePubliee(exM4, "10"));

        CalculateurMoyennes.ResultatSemestre res = CalculateurMoyennes.calculer(
                UUID.randomUUID(), INST, "etu-1", structure, ReglementNotes.parDefaut(INST, PROG), evals, notes, T0);

        assertThat(res.moyenneSemestre()).isEqualByComparingTo("11.07");
        assertThat(res.creditsAcquis()).isEqualTo(6);
        assertThat(res.creditsTotaux()).isEqualTo(10);

        CalculateurMoyennes.ResultatUe ue1 = res.ues().get(0);
        assertThat(ue1.moyenne()).isEqualByComparingTo("12.22");
        assertThat(ue1.validee()).isTrue();
        assertThat(ue1.creditsAcquis()).isEqualTo(6);
        assertThat(ue1.matieres().get(0).moyenne()).isEqualByComparingTo("13.33");
        assertThat(ue1.matieres().get(1).moyenne()).isEqualByComparingTo("10.00");

        CalculateurMoyennes.ResultatUe ue2 = res.ues().get(1);
        assertThat(ue2.moyenne()).isEqualByComparingTo("9.33");
        assertThat(ue2.validee()).isFalse();
        assertThat(ue2.creditsAcquis()).isEqualTo(0);
        assertThat(ue2.matieres().get(0).moyenne()).isEqualByComparingTo("8.33");
        assertThat(ue2.matieres().get(1).moyenne()).isEqualByComparingTo("10.33");
    }

    @Test
    void gereAbsencesJustifieesNonJustifieesRattrapageEtBrouillons() {
        UUID ueId = UUID.randomUUID();
        UUID m1Id = UUID.randomUUID();
        UUID m2Id = UUID.randomUUID();

        StructureSemestre ouvert = new StructureSemestre(INST, PROG, SEM, "S1", false, null, List.of(
                new StructureSemestre.UniteEnseignement(ueId, "UE1", "Unité", 5, List.of(
                        new StructureSemestre.MatiereAcademique(m1Id, "M1", "Mat 1", BigDecimal.ONE),
                        new StructureSemestre.MatiereAcademique(m2Id, "M2", "Mat 2", BigDecimal.ONE)))));

        // Barème sur 40 : 30/40 = 15/20
        Evaluation e1 = eval(ueId, m1Id, "Devoir /40", Evaluation.TypeEvaluation.CONTROLE_CONTINU, "40", "1", null);
        Evaluation e2 = eval(ueId, m1Id, "Exam", Evaluation.TypeEvaluation.EXAMEN, "20", "1", null);
        Evaluation r2 = eval(ueId, m1Id, "Ratt", Evaluation.TypeEvaluation.RATTRAPAGE, "20", "1", e2.id());
        Evaluation e3 = eval(ueId, m2Id, "Justifiée", Evaluation.TypeEvaluation.EXAMEN, "20", "1", null);
        Evaluation e4Brouillon = eval(ueId, m2Id, "Brouillon", Evaluation.TypeEvaluation.CONTROLE_CONTINU, "20", "1", null);

        List<Evaluation> evals = List.of(e1, e2, r2, e3, e4Brouillon);
        List<Note> notes = List.of(
                notePubliee(e1, "30"),
                notePubliee(e2, "14"),
                notePubliee(r2, "10"), // Rattrapage inférieur -> max(14, 10) = 14
                noteAbsence(e3, Note.StatutPresence.ABSENT_JUSTIFIE),
                Note.brouillon(INST, e4Brouillon, "etu-1", new BigDecimal("2"), Note.StatutPresence.PRESENT, "prof", T0));

        CalculateurMoyennes.ResultatSemestre resOuvert = CalculateurMoyennes.calculer(
                UUID.randomUUID(), INST, "etu-1", ouvert, ReglementNotes.parDefaut(INST, PROG), evals, notes, T0);

        // M2 est entièrement justifiée/brouillon -> non évaluée et retirée de l'UE
        assertThat(resOuvert.ues().getFirst().matieres().get(1).nonEvaluee()).isTrue();
        assertThat(resOuvert.ues().getFirst().moyenne()).isEqualByComparingTo("14.50");

        // Absence non justifiée : exclue avant clôture, vaut 0 après clôture
        Evaluation e5 = eval(ueId, m2Id, "Abs NJ", Evaluation.TypeEvaluation.EXAMEN, "20", "1", null);
        List<Evaluation> evalsAvecNj = List.of(e1, e2, r2, e5);
        List<Note> notesAvecNj = List.of(
                notePubliee(e1, "30"),
                notePubliee(e2, "14"),
                noteAbsence(e5, Note.StatutPresence.ABSENT_NON_JUSTIFIE));

        CalculateurMoyennes.ResultatSemestre avantCloture = CalculateurMoyennes.calculer(
                UUID.randomUUID(), INST, "etu-1", ouvert, ReglementNotes.parDefaut(INST, PROG),
                evalsAvecNj, notesAvecNj, T0);
        assertThat(avantCloture.ues().getFirst().matieres().get(1).nonEvaluee()).isTrue();

        StructureSemestre cloture = new StructureSemestre(INST, PROG, SEM, "S1", true, T0, ouvert.ues());
        CalculateurMoyennes.ResultatSemestre apresCloture = CalculateurMoyennes.calculer(
                UUID.randomUUID(), INST, "etu-1", cloture, ReglementNotes.parDefaut(INST, PROG),
                evalsAvecNj, notesAvecNj, T0);
        assertThat(apresCloture.ues().getFirst().matieres().get(1).nonEvaluee()).isFalse();
        assertThat(apresCloture.ues().getFirst().matieres().get(1).moyenne()).isEqualByComparingTo("0.00");
        assertThat(apresCloture.ues().getFirst().moyenne()).isEqualByComparingTo("7.25");
        assertThat(apresCloture.creditsAcquis()).isEqualTo(0);
    }

    @Test
    void garantitLesProprietesBornesEtCroissance() {
        UUID ueId = UUID.randomUUID();
        UUID mId = UUID.randomUUID();
        StructureSemestre structure = new StructureSemestre(INST, PROG, SEM, "S1", true, T0, List.of(
                new StructureSemestre.UniteEnseignement(ueId, "UE1", "UE", 4, List.of(
                        new StructureSemestre.MatiereAcademique(mId, "M1", "Mat", BigDecimal.ONE)))));

        Evaluation cc = eval(ueId, mId, "CC", Evaluation.TypeEvaluation.CONTROLE_CONTINU, "20", "1", null);
        Evaluation ex = eval(ueId, mId, "Exam", Evaluation.TypeEvaluation.EXAMEN, "20", "2", null);

        CalculateurMoyennes.ResultatSemestre bas = CalculateurMoyennes.calculer(
                UUID.randomUUID(), INST, "etu-1", structure, ReglementNotes.parDefaut(INST, PROG),
                List.of(cc, ex), List.of(notePubliee(cc, "8"), notePubliee(ex, "10")), T0);
        CalculateurMoyennes.ResultatSemestre haut = CalculateurMoyennes.calculer(
                UUID.randomUUID(), INST, "etu-1", structure, ReglementNotes.parDefaut(INST, PROG),
                List.of(cc, ex), List.of(notePubliee(cc, "12"), notePubliee(ex, "10")), T0);

        assertThat(bas.moyenneSemestre()).isBetween(BigDecimal.ZERO, new BigDecimal("20.00"));
        assertThat(haut.moyenneSemestre()).isBetween(BigDecimal.ZERO, new BigDecimal("20.00"));
        assertThat(haut.moyenneSemestre()).isGreaterThanOrEqualTo(bas.moyenneSemestre());
        assertThat(haut.creditsAcquis()).isGreaterThanOrEqualTo(bas.creditsAcquis());
    }

    private static Evaluation eval(UUID ueId, UUID matiereId, String titre, Evaluation.TypeEvaluation type,
            String bareme, String coef, UUID origineId) {
        return Evaluation.nouvelle(INST, PROG, SEM, ueId, matiereId, null, 1, titre, type,
                new BigDecimal(bareme), new BigDecimal(coef), T0, origineId, null, null, null, "prof-1");
    }

    private static Note notePubliee(Evaluation eval, String valeur) {
        return Note.brouillon(INST, eval, "etu-1", new BigDecimal(valeur), Note.StatutPresence.PRESENT, "prof-1", T0)
                .publier(T0).note();
    }

    private static Note noteAbsence(Evaluation eval, Note.StatutPresence absence) {
        return Note.brouillon(INST, eval, "etu-1", null, absence, "prof-1", T0).publier(T0).note();
    }
}
