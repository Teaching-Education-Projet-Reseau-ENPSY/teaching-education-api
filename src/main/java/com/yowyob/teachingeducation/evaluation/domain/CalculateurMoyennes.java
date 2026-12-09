package com.yowyob.teachingeducation.evaluation.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Moteur pur de calcul des moyennes, validation d'UE et crédits (modele-mathematique.pdf, ch. 6).
 */
public final class CalculateurMoyennes {

    private CalculateurMoyennes() {
    }

    public static ResultatSemestre calculer(
            UUID calculId,
            UUID institutionId,
            String etudiantId,
            StructureSemestre structure,
            ReglementNotes reglement,
            List<Evaluation> evaluations,
            List<Note> notesEtudiant,
            Instant calculeLe) {

        Map<UUID, Note> notesPublieesParEval = new HashMap<>();
        for (Note n : notesEtudiant) {
            if (n.estPubliee()) {
                notesPublieesParEval.put(n.evaluationId(), n);
            }
        }

        // Index des évaluations de rattrapage par évaluation d'origine
        Map<UUID, List<Evaluation>> rattrapagesParOrigine = new HashMap<>();
        Map<UUID, List<Evaluation>> evaluationsPrincipalesParMatiere = new HashMap<>();

        for (Evaluation eval : evaluations) {
            if (eval.type() == Evaluation.TypeEvaluation.RATTRAPAGE && eval.evaluationOrigineId() != null) {
                rattrapagesParOrigine.computeIfAbsent(eval.evaluationOrigineId(), ignored -> new ArrayList<>()).add(eval);
            } else {
                evaluationsPrincipalesParMatiere.computeIfAbsent(eval.matiereId(), ignored -> new ArrayList<>()).add(eval);
            }
        }

        List<ResultatUe> resultatsUe = new ArrayList<>();
        Rationnel numSemestre = Rationnel.ZERO;
        Rationnel denSemestre = Rationnel.ZERO;
        int creditsAcquisSemestre = 0;
        int creditsTotauxSemestre = 0;

        for (StructureSemestre.UniteEnseignement ue : structure.ues()) {
            creditsTotauxSemestre += ue.credits();
            List<ResultatMatiere> resultatsMatiere = new ArrayList<>();
            Rationnel numUe = Rationnel.ZERO;
            Rationnel denUe = Rationnel.ZERO;

            for (StructureSemestre.MatiereAcademique matiere : ue.matieres()) {
                List<Evaluation> evalsMatiere = evaluationsPrincipalesParMatiere.getOrDefault(matiere.matiereId(), List.of())
                        .stream()
                        .sorted(Comparator.comparing(Evaluation::dateEvaluation).thenComparing(Evaluation::id))
                        .toList();

                ResultatMatiere resMatiere = calculerMatiere(
                        matiere, evalsMatiere, rattrapagesParOrigine, notesPublieesParEval, reglement, structure.cloture());
                resultatsMatiere.add(resMatiere);

                if (!resMatiere.nonEvaluee() && resMatiere.moyenneExacte() != null) {
                    Rationnel coefMatiere = Rationnel.de(matiere.coefficient());
                    numUe = numUe.additionner(coefMatiere.multiplier(resMatiere.moyenneExacte()));
                    denUe = denUe.additionner(coefMatiere);
                }
            }

            boolean ueNonEvaluee = denUe.estZero();
            Rationnel moyenneExacteUe = ueNonEvaluee ? null : numUe.diviser(denUe);
            BigDecimal moyennePublieeUe = moyenneExacteUe == null ? null : moyenneExacteUe.arrondirCentieme();
            boolean ueValidee = !ueNonEvaluee && moyennePublieeUe.compareTo(reglement.seuilValidation()) >= 0;
            int creditsUeAcquis = ueValidee ? ue.credits() : 0;

            if (!ueNonEvaluee) {
                Rationnel poidsUe = Rationnel.de(ue.credits());
                numSemestre = numSemestre.additionner(poidsUe.multiplier(moyenneExacteUe));
                denSemestre = denSemestre.additionner(poidsUe);
            }

            creditsAcquisSemestre += creditsUeAcquis;
            resultatsUe.add(new ResultatUe(
                    ue.ueId(), ue.code(), ue.libelle(), ue.credits(), creditsUeAcquis,
                    moyennePublieeUe, moyenneExacteUe, ueNonEvaluee, ueValidee, resultatsMatiere));
        }

        boolean semestreNonEvalue = denSemestre.estZero();
        BigDecimal moyenneSemestre = semestreNonEvalue ? null : numSemestre.diviser(denSemestre).arrondirCentieme();

        if (reglement.compensationAutorisee() && !semestreNonEvalue
                && moyenneSemestre.compareTo(reglement.seuilValidation()) >= 0) {
            int creditsAvecCompensation = 0;
            List<ResultatUe> uesCompensees = new ArrayList<>(resultatsUe.size());
            for (ResultatUe r : resultatsUe) {
                if (!r.nonEvaluee() && !r.validee()) {
                    creditsAvecCompensation += r.credits();
                    uesCompensees.add(new ResultatUe(r.ueId(), r.code(), r.libelle(), r.credits(), r.credits(),
                            r.moyenne(), r.moyenneExacte(), false, true, r.matieres()));
                } else {
                    creditsAvecCompensation += r.creditsAcquis();
                    uesCompensees.add(r);
                }
            }
            resultatsUe = List.copyOf(uesCompensees);
            creditsAcquisSemestre = creditsAvecCompensation;
        }

        return new ResultatSemestre(
                calculId,
                institutionId,
                etudiantId,
                structure.programmeVersionId(),
                structure.semestreId(),
                reglement.id(),
                reglement.version(),
                reglement.seuilValidation(),
                moyenneSemestre,
                semestreNonEvalue,
                creditsAcquisSemestre,
                creditsTotauxSemestre,
                calculeLe,
                List.copyOf(resultatsUe));
    }

    private static ResultatMatiere calculerMatiere(
            StructureSemestre.MatiereAcademique matiere,
            List<Evaluation> evalsMatiere,
            Map<UUID, List<Evaluation>> rattrapagesParOrigine,
            Map<UUID, Note> notesPublieesParEval,
            ReglementNotes reglement,
            boolean semestreCloture) {

        List<DetailNoteEvaluation> details = new ArrayList<>();
        Rationnel num = Rationnel.ZERO;
        Rationnel den = Rationnel.ZERO;

        for (Evaluation eval : evalsMatiere) {
            Note notePrincipale = notesPublieesParEval.get(eval.id());
            Evaluation rattrapageRetenu = null;
            Note noteRattrapage = null;

            for (Evaluation r : rattrapagesParOrigine.getOrDefault(eval.id(), List.of())) {
                Note nr = notesPublieesParEval.get(r.id());
                if (nr != null) {
                    rattrapageRetenu = r;
                    noteRattrapage = nr;
                }
            }

            if (notePrincipale == null && noteRattrapage == null) {
                continue;
            }

            NoteSelectionnee selection = selectionnerNote(
                    eval, notePrincipale, rattrapageRetenu, noteRattrapage, reglement, semestreCloture);
            details.add(selection.detail());

            if (!selection.exclue() && selection.valeurSur20() != null) {
                Rationnel alpha = Rationnel.de(eval.coefficient());
                num = num.additionner(alpha.multiplier(selection.valeurSur20()));
                den = den.additionner(alpha);
            }
        }

        boolean nonEvaluee = den.estZero();
        Rationnel moyenneExacte = nonEvaluee ? null : num.diviser(den);
        BigDecimal moyennePubliee = moyenneExacte == null ? null : moyenneExacte.arrondirCentieme();

        return new ResultatMatiere(
                matiere.matiereId(), matiere.code(), matiere.libelle(), matiere.coefficient(),
                moyennePubliee, moyenneExacte, nonEvaluee, List.copyOf(details));
    }

    private static NoteSelectionnee selectionnerNote(
            Evaluation eval,
            Note notePrincipale,
            Evaluation rattrapage,
            Note noteRattrapage,
            ReglementNotes reglement,
            boolean semestreCloture) {

        EvaluationPartielle principale = evaluerNoteUnique(eval, notePrincipale, reglement, semestreCloture);
        EvaluationPartielle ratt = noteRattrapage == null ? null
                : evaluerNoteUnique(rattrapage, noteRattrapage, reglement, semestreCloture);

        if (ratt == null) {
            return construireSelection(eval, notePrincipale, null, null, principale);
        }
        if (principale == null) {
            return construireSelection(eval, null, rattrapage, noteRattrapage, ratt);
        }

        if (reglement.regleRattrapage() == ReglementNotes.RegleRattrapage.REMPLACEMENT) {
            return construireSelection(eval, notePrincipale, rattrapage, noteRattrapage, ratt);
        }

        // MEILLEURE_NOTE : x_j = max(x_exam, x_ratt)
        if (ratt.exclue()) {
            return construireSelection(eval, notePrincipale, rattrapage, noteRattrapage, principale);
        }
        if (principale.exclue()) {
            return construireSelection(eval, notePrincipale, rattrapage, noteRattrapage, ratt);
        }
        EvaluationPartielle meilleure = ratt.valeurSur20().compareTo(principale.valeurSur20()) >= 0 ? ratt : principale;
        return construireSelection(eval, notePrincipale, rattrapage, noteRattrapage, meilleure);
    }

    private static NoteSelectionnee construireSelection(
            Evaluation eval,
            Note notePrincipale,
            Evaluation rattrapage,
            Note noteRattrapage,
            EvaluationPartielle retenue) {
        BigDecimal affiche = retenue.exclue() || retenue.valeurSur20() == null
                ? null : retenue.valeurSur20().arrondirCentieme();
        Note source = notePrincipale != null ? notePrincipale : noteRattrapage;
        DetailNoteEvaluation detail = new DetailNoteEvaluation(
                eval.id(),
                eval.titre(),
                eval.type(),
                eval.coefficient(),
                source == null ? null : source.id(),
                source == null ? 0 : source.versionCourante(),
                rattrapage == null ? null : rattrapage.id(),
                noteRattrapage == null ? null : noteRattrapage.versionCourante(),
                affiche,
                retenue.statutPresence(),
                retenue.exclue());
        return new NoteSelectionnee(retenue.valeurSur20(), retenue.exclue(), detail);
    }

    private static EvaluationPartielle evaluerNoteUnique(
            Evaluation eval, Note note, ReglementNotes reglement, boolean semestreCloture) {
        if (note == null) {
            return null;
        }
        if (note.statutPresence() == Note.StatutPresence.ABSENT_JUSTIFIE) {
            return new EvaluationPartielle(null, Note.StatutPresence.ABSENT_JUSTIFIE, true);
        }
        if (note.statutPresence() == Note.StatutPresence.ABSENT_NON_JUSTIFIE) {
            if (semestreCloture && reglement.absenceNonJustifieeVautZero()) {
                return new EvaluationPartielle(Rationnel.ZERO, Note.StatutPresence.ABSENT_NON_JUSTIFIE, false);
            }
            return new EvaluationPartielle(null, Note.StatutPresence.ABSENT_NON_JUSTIFIE, true);
        }
        Rationnel sur20 = Rationnel.de(note.valeurBrute())
                .multiplier(Rationnel.de(20))
                .diviser(Rationnel.de(eval.bareme()));
        return new EvaluationPartielle(sur20, Note.StatutPresence.PRESENT, false);
    }

    private record EvaluationPartielle(Rationnel valeurSur20, Note.StatutPresence statutPresence, boolean exclue) {
    }

    private record NoteSelectionnee(Rationnel valeurSur20, boolean exclue, DetailNoteEvaluation detail) {
    }

    public record ResultatSemestre(
            UUID calculId,
            UUID institutionId,
            String etudiantId,
            UUID programmeVersionId,
            UUID semestreId,
            UUID reglementId,
            int reglementVersion,
            BigDecimal seuilValidation,
            BigDecimal moyenneSemestre,
            boolean nonEvalue,
            int creditsAcquis,
            int creditsTotaux,
            Instant calculeLe,
            List<ResultatUe> ues) {
    }

    public record ResultatUe(
            UUID ueId,
            String code,
            String libelle,
            int credits,
            int creditsAcquis,
            BigDecimal moyenne,
            Rationnel moyenneExacte,
            boolean nonEvaluee,
            boolean validee,
            List<ResultatMatiere> matieres) {
    }

    public record ResultatMatiere(
            UUID matiereId,
            String code,
            String libelle,
            BigDecimal coefficient,
            BigDecimal moyenne,
            Rationnel moyenneExacte,
            boolean nonEvaluee,
            List<DetailNoteEvaluation> notes) {
    }

    public record DetailNoteEvaluation(
            UUID evaluationId,
            String titre,
            Evaluation.TypeEvaluation type,
            BigDecimal coefficient,
            UUID noteId,
            int versionNote,
            UUID rattrapageEvaluationId,
            Integer rattrapageVersionNote,
            BigDecimal noteRetenueSur20,
            Note.StatutPresence statutPresence,
            boolean exclue) {
    }
}
