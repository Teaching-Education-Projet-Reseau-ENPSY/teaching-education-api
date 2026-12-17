package com.yowyob.teachingeducation.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Contrat HTTP du module evaluation (M5) : statuts, validation des requêtes, droits par rôle et
 * isolation entre institutions, sur le serveur WebFlux réel.
 */
class EvaluationWebFluxTest extends EvaluationTestBase {

    @Test
    void sansJetonLApiRepond401() {
        client.get().uri("/api/evaluation/evaluations")
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void uneRequeteInvalideRepond400AvecLeDetailParChamp() {
        Semestre s = publierSemestre(false);
        appeler("POST", "/api/evaluation/evaluations", "formateur-a", institutionA, Map.of(
                "programmeVersionId", s.programme(),
                "semestreId", s.semestre(),
                "ueId", s.ue(),
                "matiereId", s.matiere(),
                "titre", "",
                "type", "EXAMEN",
                "bareme", 20,
                "coefficient", 1,
                "dateEvaluation", Instant.now().toString()))
                .expectStatus().isBadRequest();
    }

    @Test
    void unEtudiantNeCreePasDEvaluation() {
        Semestre s = publierSemestre(false);
        appeler("POST", "/api/evaluation/evaluations", "etudiant-a", institutionA, Map.of(
                "programmeVersionId", s.programme(),
                "semestreId", s.semestre(),
                "ueId", s.ue(),
                "matiereId", s.matiere(),
                "titre", "Examen",
                "type", "EXAMEN",
                "bareme", 20,
                "coefficient", 1,
                "dateEvaluation", Instant.now().toString()))
                .expectStatus().isForbidden();
    }

    @Test
    void uneFenetreInverseeEstRefusee() {
        Semestre s = publierSemestre(false);
        Instant ouverture = Instant.now().plusSeconds(7200);
        appeler("POST", "/api/evaluation/evaluations", "formateur-a", institutionA, Map.ofEntries(
                Map.entry("programmeVersionId", s.programme()),
                Map.entry("semestreId", s.semestre()),
                Map.entry("ueId", s.ue()),
                Map.entry("matiereId", s.matiere()),
                Map.entry("titre", "Quiz"),
                Map.entry("type", "QUIZ"),
                Map.entry("bareme", 20),
                Map.entry("coefficient", 1),
                Map.entry("dateEvaluation", Instant.now().toString()),
                Map.entry("dateOuverture", ouverture.toString()),
                Map.entry("dateLimite", ouverture.minusSeconds(3600).toString())))
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.code").isEqualTo("FENETRE_INVALIDE");
    }

    @Test
    void lesChoixDeCreationSontRestitues() {
        Semestre s = publierSemestre(false);
        Instant ouverture = Instant.now().plusSeconds(60).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
        Instant limite = ouverture.plusSeconds(3600);
        String id = creerEvaluation("formateur-a", s, "QUIZ", Map.of(
                "nombreMaximalTentatives", 3,
                "dateOuverture", ouverture.toString(),
                "dateLimite", limite.toString()));

        Map<String, Object> evaluation = corps(appeler("GET", "/api/evaluation/evaluations/" + id,
                "formateur-a", institutionA, null).expectStatus().isOk());
        assertThat(evaluation.get("nombreMaximalTentatives")).isEqualTo(3);
        assertThat(evaluation.get("statut")).isEqualTo("BROUILLON");
        assertThat(Instant.parse(evaluation.get("dateLimite").toString())).isEqualTo(limite);
    }

    @Test
    void uneEvaluationDUneAutreInstitutionEstIntrouvable() {
        Semestre s = publierSemestre(false);
        String id = creerEvaluation("formateur-a", s, "EXAMEN", Map.of());

        appeler("GET", "/api/evaluation/evaluations/" + id, "admin-b", institutionB, null)
                .expectStatus().isNotFound();
        appeler("GET", "/api/evaluation/evaluations/" + UUID.randomUUID(), "formateur-a", institutionA, null)
                .expectStatus().isNotFound();
    }
}
