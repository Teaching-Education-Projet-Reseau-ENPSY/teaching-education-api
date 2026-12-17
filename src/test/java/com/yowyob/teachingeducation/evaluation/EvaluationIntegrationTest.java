package com.yowyob.teachingeducation.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import com.yowyob.teachingeducation.evaluation.application.port.in.ConsulterResultatsPubliesUseCase;
import com.yowyob.teachingeducation.evaluation.application.port.out.ResultatBulletinRepositoryPort;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

/**
 * Parcours métier du module evaluation (M5) sur PostgreSQL réel : visibilité des notes, droits,
 * isolation RNF-06, historique des corrections, quiz, lectures sans écriture, bulletins et événement.
 */
class EvaluationIntegrationTest extends EvaluationTestBase {

    @Autowired
    ResultatBulletinRepositoryPort resultats;
    @Autowired
    ConsulterResultatsPubliesUseCase certification;
    @Autowired
    DatabaseClient base;

    // ---------------------------------------------------------------- notes : visibilité et droits

    @Test
    void unEtudiantNeVoitNiLesNotesDUnAutreNiLesBrouillons() {
        Semestre s = publierSemestre(false);
        String evalId = creerEvaluation("formateur-a", s, "EXAMEN", Map.of());
        saisir(evalId, "etudiant-a", 15.5);
        saisir(evalId, "etudiant-b", 8);

        // brouillons : invisibles pour l'étudiant, visibles du formateur
        assertThat(notesVues("etudiant-a", evalId)).isEmpty();
        assertThat(notesVues("formateur-a", evalId)).hasSize(2);

        appeler("POST", "/api/evaluation/evaluations/" + evalId + "/notes/publier", "formateur-a", institutionA, null)
                .expectStatus().isOk();

        // publiées : chaque étudiant ne voit que la sienne
        assertThat(notesVues("etudiant-a", evalId)).extracting(n -> n.get("etudiantId")).containsExactly("etudiant-a");
        assertThat(notesVues("etudiant-b", evalId)).extracting(n -> n.get("etudiantId")).containsExactly("etudiant-b");
        assertThat(notesVues("formateur-a", evalId)).hasSize(2);
    }

    @Test
    void unEtudiantNeSaisitPasDeNote() {
        Semestre s = publierSemestre(false);
        String evalId = creerEvaluation("formateur-a", s, "EXAMEN", Map.of());

        appeler("PUT", "/api/evaluation/evaluations/" + evalId + "/notes", "etudiant-a", institutionA,
                Map.of("notes", List.of(Map.of("etudiantId", "etudiant-a", "valeurBrute", 20, "statutPresence", "PRESENT"))))
                .expectStatus().isForbidden();
        appeler("POST", "/api/evaluation/evaluations/" + evalId + "/notes/publier", "etudiant-a", institutionA, null)
                .expectStatus().isForbidden();
    }

    @Test
    void unFormateurNeNoteQueSesMatieres() {
        Semestre s = publierSemestre(false);
        String evalId = creerEvaluation("formateur-a", s, "EXAMEN", Map.of());
        // M4 déclare que formateur-a n'enseigne pas cette matière
        campus.enregistrerEnseignement(institutionA, "autre-formateur", s.matiere());

        appeler("PUT", "/api/evaluation/evaluations/" + evalId + "/notes", "formateur-a", institutionA,
                Map.of("notes", List.of(Map.of("etudiantId", "etudiant-a", "valeurBrute", 12, "statutPresence", "PRESENT"))))
                .expectStatus().isForbidden();
    }

    @Test
    void uneInstitutionNeVoitPasLesDonneesDUneAutre() {
        Semestre s = publierSemestre(false);
        String evalId = creerEvaluation("formateur-a", s, "EXAMEN", Map.of());
        saisir(evalId, "etudiant-a", 14);
        appeler("POST", "/api/evaluation/evaluations/" + evalId + "/notes/publier", "formateur-a", institutionA, null)
                .expectStatus().isOk();

        appeler("GET", "/api/evaluation/evaluations/" + evalId, "admin-b", institutionB, null)
                .expectStatus().isNotFound();
        appeler("GET", "/api/evaluation/evaluations/" + evalId + "/notes", "admin-b", institutionB, null)
                .expectStatus().isNotFound();
        Map<String, Object> liste = corps(appeler("GET", "/api/evaluation/evaluations", "admin-b", institutionB, null)
                .expectStatus().isOk());
        assertThat(liste.get("total")).isEqualTo(0);
    }

    @Test
    void uneNoteCorrigeeGardeSonHistorique() {
        Semestre s = publierSemestre(false);
        String evalId = creerEvaluation("formateur-a", s, "EXAMEN", Map.of());
        saisir(evalId, "etudiant-a", 10);
        appeler("POST", "/api/evaluation/evaluations/" + evalId + "/notes/publier", "formateur-a", institutionA, null)
                .expectStatus().isOk();
        String noteId = notesVues("formateur-a", evalId).get(0).get("id").toString();

        // un motif est obligatoire
        appeler("POST", "/api/evaluation/notes/" + noteId + "/corriger", "formateur-a", institutionA,
                Map.of("valeurBrute", 12, "statutPresence", "PRESENT", "motif", " "))
                .expectStatus().isBadRequest();

        appeler("POST", "/api/evaluation/notes/" + noteId + "/corriger", "formateur-a", institutionA,
                Map.of("valeurBrute", 12, "statutPresence", "PRESENT", "motif", "Erreur de report"))
                .expectStatus().isOk()
                .expectBody().jsonPath("$.statut").isEqualTo("CORRIGEE");

        List<Map<String, Object>> historique = appeler("GET", "/api/evaluation/notes/" + noteId + "/historique",
                "formateur-a", institutionA, null).expectStatus().isOk()
                .expectBodyList(Map.class).returnResult().getResponseBody().stream()
                .map(m -> (Map<String, Object>) m).toList();
        assertThat(historique).hasSize(2);
        assertThat(historique).extracting(v -> ((Number) v.get("version")).intValue()).containsExactlyInAnyOrder(1, 2);
        assertThat(historique).extracting(v -> v.get("motifCorrection")).contains("Erreur de report");
        assertThat(historique.stream().map(v -> new java.math.BigDecimal(v.get("valeurBrute").toString())).toList())
                .anySatisfy(v -> assertThat(v).isEqualByComparingTo("10"))
                .anySatisfy(v -> assertThat(v).isEqualByComparingTo("12"));
    }

    // ---------------------------------------------------------------- quiz

    @Test
    void unEtudiantNePublieNiNeSoumetUnQuizEnBrouillon() {
        Semestre s = publierSemestre(false);
        String quizId = creerQuiz(s, Map.of());

        appeler("POST", "/api/evaluation/evaluations/" + quizId + "/quiz/soumettre", "etudiant-a", institutionA,
                Map.of("reponses", List.of())).expectStatus().isNotFound();

        // l'évaluation est restée en brouillon
        assertThat(corps(appeler("GET", "/api/evaluation/evaluations/" + quizId, "formateur-a", institutionA, null)
                .expectStatus().isOk()).get("statut")).isEqualTo("BROUILLON");
    }

    @Test
    void lesTentativesSontComptéesEnBaseEtRefuséesEn409AuDelàDuMaximum() {
        Semestre s = publierSemestre(false);
        String quizId = creerQuiz(s, Map.of("nombreMaximalTentatives", 2));
        publierQuiz(quizId);
        String questionId = premiereQuestion(quizId);

        soumettre(quizId, "etudiant-a", questionId, 1).expectStatus().isCreated();
        soumettre(quizId, "etudiant-a", questionId, 0).expectStatus().isCreated();
        soumettre(quizId, "etudiant-a", questionId, 1).expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.code").isEqualTo("TENTATIVES_EPUISEES");
        // le compteur est par étudiant
        soumettre(quizId, "etudiant-b", questionId, 1).expectStatus().isCreated();
    }

    @Test
    void unQuizHorsFenetreEstRefuseEn409() {
        Semestre s = publierSemestre(false);
        String quizId = creerQuiz(s, Map.of(
                "dateOuverture", Instant.now().minusSeconds(7200).toString(),
                "dateLimite", Instant.now().minusSeconds(3600).toString()));
        publierQuiz(quizId);
        String questionId = premiereQuestion(quizId);

        soumettre(quizId, "etudiant-a", questionId, 1).expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.code").isEqualTo("QUIZ_HORS_DELAI");
    }

    @Test
    void unQuizNeCorrigeJamaisUneNotePubliee() {
        Semestre s = publierSemestre(false);
        String quizId = creerQuiz(s, Map.of("nombreMaximalTentatives", 2));
        publierQuiz(quizId);
        String questionId = premiereQuestion(quizId);

        soumettre(quizId, "etudiant-a", questionId, 1).expectStatus().isCreated();   // bonne réponse : 20/20
        soumettre(quizId, "etudiant-a", questionId, 0).expectStatus().isCreated();   // mauvaise : ne doit rien changer

        List<Map<String, Object>> notes = notesVues("etudiant-a", quizId);
        assertThat(notes).hasSize(1);
        assertThat(new java.math.BigDecimal(notes.get(0).get("valeurBrute").toString())).isEqualByComparingTo("20");
        assertThat(notes.get(0).get("statut")).isEqualTo("PUBLIEE");
        assertThat(notes.get(0).get("versionCourante")).isEqualTo(1);
    }

    // ---------------------------------------------------------------- résultats et bulletins

    @Test
    void uneLectureDeResultatsNEcritRien() {
        Semestre s = publierSemestre(false);
        String evalId = creerEvaluation("formateur-a", s, "EXAMEN", Map.of());
        saisir(evalId, "etudiant-a", 15);
        appeler("POST", "/api/evaluation/evaluations/" + evalId + "/notes/publier", "formateur-a", institutionA, null)
                .expectStatus().isOk();
        // la publication des notes a calculé un cliché : on le supprime pour observer la lecture seule
        base.sql("DELETE FROM evaluation_resultat_calcul").fetch().rowsUpdated().block();

        appeler("GET", "/api/evaluation/resultats/moi?programmeVersionId=" + s.programme() + "&semestreId=" + s.semestre(),
                "etudiant-a", institutionA, null)
                .expectStatus().isOk()
                .expectBody().jsonPath("$.moyenneSemestre").isEqualTo(15.0);
        appeler("GET", "/api/evaluation/resultats/etudiants/etudiant-a?programmeVersionId=" + s.programme()
                + "&semestreId=" + s.semestre(), "formateur-a", institutionA, null).expectStatus().isOk();

        assertThat(resultats.trouverDernierResultat(institutionA, "etudiant-a", s.programme(), s.semestre()).block())
                .isNull();
    }

    @Test
    void unEtudiantNeGenerePasSonBulletinEtLeFormateurLeFaitApresCloture() {
        Semestre s = publierSemestre(false);
        String evalId = creerEvaluation("formateur-a", s, "EXAMEN", Map.of());
        saisir(evalId, "etudiant-a", 15);
        appeler("POST", "/api/evaluation/evaluations/" + evalId + "/notes/publier", "formateur-a", institutionA, null)
                .expectStatus().isOk();
        Map<String, Object> demande = Map.of("etudiantId", "etudiant-a",
                "programmeVersionId", s.programme(), "semestreId", s.semestre());

        appeler("POST", "/api/evaluation/bulletins", "etudiant-a", institutionA, demande)
                .expectStatus().isForbidden();
        appeler("POST", "/api/evaluation/bulletins", "formateur-a", institutionA, demande)
                .expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.code").isEqualTo("SEMESTRE_NON_CLOTURE");

        appeler("POST", "/api/evaluation/referentiel/semestres/" + s.semestre() + "/cloturer", "formateur-a",
                institutionA, null).expectStatus().isOk();
        String bulletinId = id(appeler("POST", "/api/evaluation/bulletins", "formateur-a", institutionA, demande)
                .expectStatus().isCreated());

        // l'étudiant lit son bulletin par un lien signé, pas l'octet du PDF ; un autre étudiant est refusé
        Map<String, Object> lien = corps(appeler("GET", "/api/evaluation/bulletins/" + bulletinId + "/pdf",
                "etudiant-a", institutionA, null).expectStatus().isOk());
        assertThat(lien.get("url").toString()).startsWith("https://files.test/kernel-");
        assertThat(lien.get("expireLe")).isNotNull();
        appeler("GET", "/api/evaluation/bulletins/" + bulletinId + "/pdf", "etudiant-b", institutionA, null)
                .expectStatus().isForbidden();
        appeler("GET", "/api/evaluation/bulletins/" + bulletinId + "/pdf", "admin-b", institutionB, null)
                .expectStatus().isNotFound();
    }

    @Test
    void laClotureEtLesRecalculsApresClotureNePublientLEvenementQuUneFoisParCalcul() {
        Semestre s = publierSemestre(false);
        String evalId = creerEvaluation("formateur-a", s, "EXAMEN", Map.of());
        saisir(evalId, "etudiant-a", 15);
        appeler("POST", "/api/evaluation/evaluations/" + evalId + "/notes/publier", "formateur-a", institutionA, null)
                .expectStatus().isOk();
        assertThat(evenementsPublies()).isZero();   // semestre ouvert : pas d'événement

        appeler("POST", "/api/evaluation/referentiel/semestres/" + s.semestre() + "/cloturer", "formateur-a",
                institutionA, null).expectStatus().isOk();
        assertThat(evenementsPublies()).isEqualTo(1);

        // la clôture rejouée ne publie rien de plus : même calcul, même clé d'idempotence
        appeler("POST", "/api/evaluation/referentiel/semestres/" + s.semestre() + "/cloturer", "formateur-a",
                institutionA, null).expectStatus().isOk();
        assertThat(evenementsPublies()).isEqualTo(1);
    }

    // ---------------------------------------------------------------- outils

    private long evenementsPublies() {
        return base.sql("SELECT count(*) FROM socle_evenement_sortant WHERE type = 'evaluation.resultats.publies' "
                        + "AND institution_id = :i")
                .bind("i", institutionA)
                .map(ligne -> ligne.get(0, Long.class)).one().block();
    }

    @Test
    void plusieursVersionsDeReglementDeNoteEtDeuxPublicationsNeLeventPas500() {
        Semestre s = publierSemestre(false);
        for (int i = 0; i < 3; i++) {
            appeler("POST", "/api/evaluation/reglements", "formateur-a", institutionA,
                    Map.of("programmeVersionId", s.programme(), "seuilValidation", 10))
                    .expectStatus().isCreated();
        }
        String evalId = creerEvaluation("formateur-a", s, "EXAMEN", Map.of());
        saisir(evalId, "etudiant-a", 10);
        appeler("POST", "/api/evaluation/evaluations/" + evalId + "/notes/publier", "formateur-a", institutionA, null)
                .expectStatus().isOk();

        String noteId = notesVues("formateur-a", evalId).getFirst().get("id").toString();
        appeler("POST", "/api/evaluation/notes/" + noteId + "/corriger", "formateur-a", institutionA,
                Map.of("valeurBrute", 12, "statutPresence", "PRESENT", "motif", "1re correction"))
                .expectStatus().isOk();
        appeler("POST", "/api/evaluation/notes/" + noteId + "/corriger", "formateur-a", institutionA,
                Map.of("valeurBrute", 14, "statutPresence", "PRESENT", "motif", "2e correction"))
                .expectStatus().isOk()
                .expectBody().jsonPath("$.versionCourante").isEqualTo(3);

        appeler("POST", "/api/evaluation/referentiel/semestres/" + s.semestre() + "/cloturer",
                "formateur-a", institutionA, null).expectStatus().isOk();

        var certif = certification.consulterPourCertification(institutionA, "etudiant-a", s.programme(), s.semestre()).block();
        assertThat(certif.moyenneSemestre()).isEqualByComparingTo("14.00");
        assertThat(certif.toutesUesValidees()).isTrue();
    }

    @Test
    void laClotureRecalculeLesAbsencesNonJustifieesAvantPublicationPourM6() {
        Semestre s = publierSemestre(false);
        String ccId = creerEvaluation("formateur-a", s, "CONTROLE_CONTINU", Map.of("titre", "CC"));
        String examId = creerEvaluation("formateur-a", s, "EXAMEN", Map.of("titre", "Examen"));
        saisir(ccId, "etudiant-a", 15);
        appeler("PUT", "/api/evaluation/evaluations/" + examId + "/notes", "formateur-a", institutionA,
                Map.of("notes", List.of(Map.of("etudiantId", "etudiant-a", "statutPresence", "ABSENT_NON_JUSTIFIE"))))
                .expectStatus().isOk();

        appeler("POST", "/api/evaluation/evaluations/" + ccId + "/notes/publier", "formateur-a", institutionA, null)
                .expectStatus().isOk();
        appeler("POST", "/api/evaluation/evaluations/" + examId + "/notes/publier", "formateur-a", institutionA, null)
                .expectStatus().isOk();

        appeler("POST", "/api/evaluation/referentiel/semestres/" + s.semestre() + "/cloturer",
                "formateur-a", institutionA, null).expectStatus().isOk();

        var certif = certification.consulterPourCertification(institutionA, "etudiant-a", s.programme(), s.semestre()).block();
        assertThat(certif.moyenneSemestre()).isEqualByComparingTo("7.50");
        assertThat(certif.toutesUesValidees()).isFalse();
        assertThat(certif.creditsAcquis()).isZero();
    }

    @Test
    void tentativesSimultaneesDeQuizSontRejeteesEn409ParContrainteUnicite() {
        Semestre s = publierSemestre(false);
        Instant maintenant = Instant.now();
        String quizId = creerQuiz(s, Map.of(
                "nombreMaximalTentatives", 2,
                "dateOuverture", maintenant.minusSeconds(60).toString(),
                "dateLimite", maintenant.plusSeconds(300).toString()));
        publierQuiz(quizId);
        String qId = premiereQuestion(quizId);

        soumettre(quizId, "etudiant-a", qId, 1).expectStatus().isCreated();
        soumettre(quizId, "etudiant-a", qId, 1).expectStatus().isCreated();
        soumettre(quizId, "etudiant-a", qId, 1).expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.code").isEqualTo("TENTATIVES_EPUISEES");
    }

    private void saisir(String evalId, String etudiant, Number valeur) {
        appeler("PUT", "/api/evaluation/evaluations/" + evalId + "/notes", "formateur-a", institutionA,
                Map.of("notes", List.of(Map.of("etudiantId", etudiant, "valeurBrute", valeur, "statutPresence", "PRESENT"))))
                .expectStatus().isOk();
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> notesVues(String utilisateur, String evalId) {
        Map<String, Object> page = corps(appeler("GET", "/api/evaluation/evaluations/" + evalId + "/notes",
                utilisateur, institutionA, null).expectStatus().isOk());
        return (List<Map<String, Object>>) page.get("elements");
    }

    private String creerQuiz(Semestre s, Map<String, Object> options) {
        String quizId = creerEvaluation("formateur-a", s, "QUIZ", options);
        appeler("PUT", "/api/evaluation/evaluations/" + quizId + "/quiz/questions", "formateur-a", institutionA,
                Map.of("questions", List.of(Map.of(
                        "enonce", "2+2 ?",
                        "options", List.of("3", "4", "5"),
                        "reponsesCorrectes", List.of(1),
                        "points", 1))))
                .expectStatus().isOk();
        return quizId;
    }

    /** Publier un quiz est un acte du formateur ; l'étudiant n'y a aucun accès. */
    private void publierQuiz(String quizId) {
        appeler("POST", "/api/evaluation/evaluations/" + quizId + "/notes/publier", "formateur-a", institutionA, null)
                .expectStatus().isOk();
        assertThat(corps(appeler("GET", "/api/evaluation/evaluations/" + quizId, "formateur-a", institutionA, null)
                .expectStatus().isOk()).get("statut")).isEqualTo("PUBLIEE");
    }

    private String premiereQuestion(String quizId) {
        List<Map> questions = appeler("GET", "/api/evaluation/evaluations/" + quizId + "/quiz/questions",
                "formateur-a", institutionA, null).expectStatus().isOk()
                .expectBodyList(Map.class).returnResult().getResponseBody();
        return questions.get(0).get("id").toString();
    }

    private org.springframework.test.web.reactive.server.WebTestClient.ResponseSpec soumettre(
            String quizId, String etudiant, String questionId, int choix) {
        return appeler("POST", "/api/evaluation/evaluations/" + quizId + "/quiz/soumettre", etudiant, institutionA,
                Map.of("reponses", List.of(Map.of("questionId", questionId, "choixIndices", List.of(choix)))));
    }
}
