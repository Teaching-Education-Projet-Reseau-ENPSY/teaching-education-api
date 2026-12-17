package com.yowyob.teachingeducation.evaluation.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DevoirEtNoteDomainTest {

    private static final UUID INST = UUID.randomUUID();
    private static final UUID MAT = UUID.randomUUID();
    private static final Instant T0 = Instant.parse("2026-12-09T10:00:00Z");

    @Test
    void devoirVersionneApresPublicationEtMarqueLesDepotsEnRetard() {
        Devoir brouillon = Devoir.nouveau(INST, MAT, "TP Réseaux", "Faire un ping",
                T0.plusSeconds(3600), 1024L, "pdf,zip", "prof-1");
        Devoir publie = brouillon.publier(T0);
        Devoir modifie = publie.modifier("TP Réseaux v2", "Faire un ping et traceroute",
                T0.plusSeconds(7200), 2048L, "pdf", T0.plusSeconds(10));

        assertThat(modifie.version()).isEqualTo(2);

        // Dépôt valide dans les temps
        DepotDevoir aLHeure = DepotDevoir.nouveau(modifie, "etu-1", 1, null, "f-1", "tp.pdf", "pdf", 512L,
                T0.plusSeconds(100));
        assertThat(aLHeure.estEnRetard()).isFalse();
        assertThat(aLHeure.accuseReception()).startsWith("ACC-");

        // Dépôt en retard mais accepté et marqué
        DepotDevoir enRetard = DepotDevoir.nouveau(modifie, "etu-1", 2, "Texte réponse", null, null, null, null,
                T0.plusSeconds(9000));
        assertThat(enRetard.estEnRetard()).isTrue();
        assertThat(enRetard.numeroTentative()).isEqualTo(2);

        // Type non autorisé ou taille dépassée refusés
        assertThatThrownBy(() -> DepotDevoir.nouveau(modifie, "etu-1", 3, null, "f-2", "hack.exe", "exe", 100L, T0))
                .isInstanceOf(EvaluationRegleException.class)
                .hasMessageContaining("Type de fichier");
        assertThatThrownBy(() -> DepotDevoir.nouveau(modifie, "etu-1", 3, null, "f-2", "gros.pdf", "pdf", 5000L, T0))
                .isInstanceOf(EvaluationRegleException.class)
                .hasMessageContaining("taille");

        // Devoir fermé refuse tout dépôt
        Devoir ferme = modifie.fermer(T0.plusSeconds(10000));
        assertThatThrownBy(() -> DepotDevoir.nouveau(ferme, "etu-1", 3, "tard", null, null, null, null, T0))
                .isInstanceOf(EvaluationRegleException.class)
                .hasMessageContaining("fermé");
    }

    @Test
    void notePublieeExigeUnMotifPourEtreCorrigeeEtChaineLesVersions() {
        Evaluation eval = Evaluation.nouvelle(INST, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), MAT,
                null, 1, "Examen", Evaluation.TypeEvaluation.EXAMEN, new BigDecimal("20"), BigDecimal.ONE, T0, null, null, null, null, "prof");

        Note brouillon = Note.brouillon(INST, eval, "etu-1", new BigDecimal("12.50"),
                Note.StatutPresence.PRESENT, "prof", T0);
        Note.PublicationNote pub = brouillon.publier(T0.plusSeconds(60));
        assertThat(pub.note().statut()).isEqualTo(Note.StatutNote.PUBLIEE);
        assertThat(pub.versionInitiale().version()).isEqualTo(1);

        assertThatThrownBy(() -> pub.note().corriger(new BigDecimal("14.00"), Note.StatutPresence.PRESENT,
                eval.bareme(), "   ", pub.versionInitiale().id(), "prof", T0.plusSeconds(120)))
                .isInstanceOf(EvaluationRegleException.class)
                .extracting(e -> ((EvaluationRegleException) e).code())
                .isEqualTo("MOTIF_CORRECTION_OBLIGATOIRE");

        Note.CorrectionNote corr = pub.note().corriger(new BigDecimal("14.00"), Note.StatutPresence.PRESENT,
                eval.bareme(), "Erreur de comptage question 3", pub.versionInitiale().id(), "prof", T0.plusSeconds(120));
        assertThat(corr.note().statut()).isEqualTo(Note.StatutNote.CORRIGEE);
        assertThat(corr.note().versionCourante()).isEqualTo(2);
        assertThat(corr.nouvelleVersion().versionPrecedenteId()).isEqualTo(pub.versionInitiale().id());
        assertThat(corr.nouvelleVersion().motifCorrection()).isEqualTo("Erreur de comptage question 3");
    }

    @Test
    void quizAutocorrigeCalculeExactementLaNoteSurLeBareme() {
        UUID evalId = UUID.randomUUID();
        Evaluation quiz = new Evaluation(evalId, INST, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), MAT,
                null, 1, "Quiz 1", Evaluation.TypeEvaluation.QUIZ, new BigDecimal("20"), BigDecimal.ONE, T0, null,
                1, null, null, Evaluation.StatutEvaluation.PUBLIEE, "prof", T0);

        QuestionQuiz q1 = new QuestionQuiz(UUID.randomUUID(), INST, evalId, 1, "2+2 ?",
                List.of("3", "4", "5"), Set.of(1), new BigDecimal("2"));
        QuestionQuiz q2 = new QuestionQuiz(UUID.randomUUID(), INST, evalId, 2, "Protocoles transport ?",
                List.of("TCP", "IP", "UDP"), Set.of(0, 2), new BigDecimal("4"));

        TentativeQuiz tentative = TentativeQuiz.autocorriger(quiz, "etu-1", 1, List.of(q1, q2),
                Map.of(q1.id(), Set.of(1), q2.id(), Set.of(0)), T0);

        assertThat(tentative.scoreObtenu()).isEqualByComparingTo("2.0000");
        assertThat(tentative.scoreMax()).isEqualByComparingTo("6.0000");
        // (2 / 6) * 20 = 6.6667
        assertThat(tentative.noteSurBareme()).isEqualByComparingTo("6.6667");
    }
}
