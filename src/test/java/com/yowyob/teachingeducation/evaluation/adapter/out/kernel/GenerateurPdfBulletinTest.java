package com.yowyob.teachingeducation.evaluation.adapter.out.kernel;

import static org.assertj.core.api.Assertions.assertThat;

import com.yowyob.teachingeducation.evaluation.domain.CalculateurMoyennes;
import com.yowyob.teachingeducation.evaluation.domain.Evaluation;
import com.yowyob.teachingeducation.evaluation.domain.Note;
import com.yowyob.teachingeducation.evaluation.domain.ReglementNotes;
import com.yowyob.teachingeducation.evaluation.domain.StructureSemestre;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GenerateurPdfBulletinTest {

    @Test
    void genereUnBulletinPdfValideEtMultiPagesSiNecessaire() {
        UUID inst = UUID.randomUUID();
        UUID prog = UUID.randomUUID();
        UUID sem = UUID.randomUUID();
        Instant t0 = Instant.parse("2026-12-09T10:00:00Z");

        List<StructureSemestre.UniteEnseignement> ues = new ArrayList<>();
        List<Evaluation> evals = new ArrayList<>();
        List<Note> notes = new ArrayList<>();
        for (int i = 1; i <= 15; i++) {
            UUID ueId = UUID.randomUUID();
            UUID matId = UUID.randomUUID();
            ues.add(new StructureSemestre.UniteEnseignement(ueId, "UE" + i, "Unité " + i, 2, List.of(
                    new StructureSemestre.MatiereAcademique(matId, "M" + i, "Matière " + i, BigDecimal.ONE))));
            Evaluation e = Evaluation.nouvelle(inst, prog, sem, ueId, matId, null, 1, "Examen " + i,
                    Evaluation.TypeEvaluation.EXAMEN, new BigDecimal("20"), BigDecimal.ONE, t0, null, null, null, null, "prof");
            evals.add(e);
            notes.add(Note.brouillon(inst, e, "etu-42", new BigDecimal("14.50"),
                    Note.StatutPresence.PRESENT, "prof", t0).publier(t0).note());
        }

        StructureSemestre structure = new StructureSemestre(inst, prog, sem, "Semestre 1", true, t0, ues);
        CalculateurMoyennes.ResultatSemestre resultat = CalculateurMoyennes.calculer(
                UUID.randomUUID(), inst, "etu-42", structure, ReglementNotes.parDefaut(inst, prog), evals, notes, t0);

        byte[] pdf = new GenerateurPdfBulletinAdapter().genererBulletinPdf(inst, structure, resultat, 1, t0);
        String texteBrut = new String(pdf, StandardCharsets.ISO_8859_1);

        assertThat(texteBrut).startsWith("%PDF-1.4\n");
        assertThat(texteBrut).endsWith("%%EOF\n");
        assertThat(texteBrut).contains("RELEVE DE NOTES ET BULLETIN");
        assertThat(texteBrut).contains("etu-42");
        assertThat(texteBrut).contains("Version bulletin : v1");
        assertThat(texteBrut).contains("14.50 / 20");
        assertThat(texteBrut).contains("/Count 2");
    }
}
