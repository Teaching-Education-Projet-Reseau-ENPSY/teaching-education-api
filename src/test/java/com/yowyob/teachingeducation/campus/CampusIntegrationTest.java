package com.yowyob.teachingeducation.campus;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.yowyob.teachingeducation.kernel.KernelClientProperties;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.SecuriteConfiguration;
import com.yowyob.teachingeducation.shared.securite.SecuriteProperties;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "yowyob.kernel.tenant-id=" + CampusIntegrationTest.TENANT,
    "teaching.securite.verifier-tenant=true"
})
class CampusIntegrationTest {

    static final String TENANT = "tenant-campus-test";
    static final RSAKey CLE = genererCle();

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void base(DynamicPropertyRegistry registre) {
        String hote = POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/" + POSTGRES.getDatabaseName();
        registre.add("spring.r2dbc.url", () -> "r2dbc:postgresql://" + hote);
        registre.add("spring.r2dbc.username", POSTGRES::getUsername);
        registre.add("spring.r2dbc.password", POSTGRES::getPassword);
        registre.add("spring.liquibase.url", POSTGRES::getJdbcUrl);
        registre.add("spring.liquibase.user", POSTGRES::getUsername);
        registre.add("spring.liquibase.password", POSTGRES::getPassword);
    }

    @TestConfiguration
    static class JetonsDeTest {
        @Bean
        @Primary
        ReactiveJwtDecoder decodeurDeTest(SecuriteProperties proprietes, KernelClientProperties kernel)
                throws JOSEException {
            NimbusReactiveJwtDecoder decodeur = NimbusReactiveJwtDecoder.withPublicKey(CLE.toRSAPublicKey()).build();
            decodeur.setJwtValidator(SecuriteConfiguration.validateurs(proprietes, kernel.tenantId()));
            return decodeur;
        }
    }

    @Value("${local.server.port}")
    int port;

    @Autowired
    GererAutorisationsUseCase autorisations;

    @Autowired
    DatabaseClient baseDeDonnees;

    WebTestClient client;
    UUID institutionA;
    UUID institutionB;

    @BeforeEach
    void preparer() {
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(20)).build();
        institutionA = UUID.randomUUID();
        institutionB = UUID.randomUUID();
        autorisations.attribuer(institutionA, "admin-a", RoleCampus.ADMINISTRATEUR).block();
        autorisations.attribuer(institutionA, "formateur-a1", RoleCampus.FORMATEUR).block();
        autorisations.attribuer(institutionA, "formateur-a2", RoleCampus.FORMATEUR).block();
        autorisations.attribuer(institutionA, "etudiant-a1", RoleCampus.ETUDIANT).block();
        autorisations.attribuer(institutionA, "etudiant-a2", RoleCampus.ETUDIANT).block();
        autorisations.attribuer(institutionB, "admin-b", RoleCampus.ADMINISTRATEUR).block();
        autorisations.attribuer(institutionB, "etudiant-b", RoleCampus.ETUDIANT).block();
    }

    @Test
    void fluxCompletProgrammeClasseRessourceEtIsolation() {
        // 1. Création d'un programme (BROUILLON), d'une UE et d'une matière par admin-a dans institution A
        String progA = client.post().uri("/api/campus/programmes")
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("intitule", "Master Génie Logiciel", "annee", "2026-2027"))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();

        // Un étudiant ne voit pas les programmes en brouillon
        Map<?, ?> programmesEtudiantAvant = client.get().uri("/api/campus/programmes")
                .headers(h -> h.setBearerAuth(jeton("etudiant-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class).returnResult().getResponseBody();
        assertThat((List<?>) programmesEtudiantAvant.get("elements")).isEmpty();

        client.get().uri("/api/campus/programmes/{id}", progA)
                .headers(h -> h.setBearerAuth(jeton("etudiant-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isForbidden();

        // Inscription à un programme en brouillon refusée
        client.post().uri("/api/campus/inscriptions")
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("etudiantId", "etudiant-a1", "programmeId", progA))
                .exchange()
                .expectStatus().is4xxClientError();

        // Nouvelle version refusée tant que le programme est en brouillon
        client.post().uri("/api/campus/programmes/{id}/nouvelle-version", progA)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().is4xxClientError();

        String ueA = client.post().uri("/api/campus/programmes/{id}/ues", progA)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("code", "INF401", "intitule", "Architecture Distribuée", "credits", 6))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();

        String matiereA = client.post().uri("/api/campus/ues/{ueId}/matieres", ueA)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("formateurId", "formateur-a1", "intitule", "Systèmes Réactifs", "coefficient", 2.0))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();

        // 2. Publication du programme via PATCH /publication
        client.patch().uri("/api/campus/programmes/{id}/publication", progA)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isOk();

        // Une fois publié, le programme est visible par l'étudiant
        client.get().uri("/api/campus/programmes/{id}", progA)
                .headers(h -> h.setBearerAuth(jeton("etudiant-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isOk();

        // Modification directe interdite après publication
        client.post().uri("/api/campus/programmes/{id}/ues", progA)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("code", "INF402", "intitule", "UE Interdite Après Publication", "credits", 4))
                .exchange()
                .expectStatus().is4xxClientError();

        // Nouvelle version du programme (v2 en BROUILLON) autorisée depuis un programme publié
        Map<?, ?> progV2 = client.post().uri("/api/campus/programmes/{id}/nouvelle-version", progA)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody();
        assertThat(progV2.get("version")).isEqualTo(2);
        assertThat(progV2.get("etat")).isEqualTo("BROUILLON");

        // Point 6 : un second appel à nouvelle-version sur le même programme est refusé (409 Conflit)
        client.post().uri("/api/campus/programmes/{id}/nouvelle-version", progA)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isEqualTo(409);

        // 3. Inscription valide d'un étudiant de l'institution à un programme publié
        client.post().uri("/api/campus/inscriptions")
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("etudiantId", "etudiant-b", "programmeId", progA))
                .exchange()
                .expectStatus().is4xxClientError();

        String inscriptionId = client.post().uri("/api/campus/inscriptions")
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("etudiantId", "etudiant-a1", "programmeId", progA))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();

        assertThat(typesEvenementsPublies(institutionA)).containsExactly("campus.inscription.creee");

        // Doublon d'inscription avec espaces autour de etudiantId -> refusé (409)
        client.post().uri("/api/campus/inscriptions")
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("etudiantId", "  etudiant-a1  ", "programmeId", progA))
                .exchange()
                .expectStatus().isEqualTo(409);

        // 4. Isolation : le programme de A est introuvable (404) depuis institution B
        client.get().uri("/api/campus/programmes/{id}", progA)
                .headers(h -> h.setBearerAuth(jeton("admin-b")))
                .header("X-Institution-Id", institutionB.toString())
                .exchange()
                .expectStatus().isNotFound();

        // 5. Une classe rattachée au programme d'une autre institution est refusée
        String progB = client.post().uri("/api/campus/programmes")
                .headers(h -> h.setBearerAuth(jeton("admin-b")))
                .header("X-Institution-Id", institutionB.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("intitule", "Programme B", "annee", "2026-2027"))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();

        client.post().uri("/api/campus/classes")
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("nom", "Classe Inter-Tenant", "anneeAcademique", "2026-2027", "programmeId", progB))
                .exchange()
                .expectStatus().is4xxClientError();

        // Matière seule (sans programmeId dans la requête) dont le programme parent est en BROUILLON -> refusée
        String ueB = client.post().uri("/api/campus/programmes/{id}/ues", progB)
                .headers(h -> h.setBearerAuth(jeton("admin-b")))
                .header("X-Institution-Id", institutionB.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("code", "INF501", "intitule", "UE Brouillon B", "credits", 5))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();

        String matiereB = client.post().uri("/api/campus/ues/{ueId}/matieres", ueB)
                .headers(h -> h.setBearerAuth(jeton("admin-b")))
                .header("X-Institution-Id", institutionB.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("intitule", "Matière Brouillon B", "coefficient", 1.0))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();

        client.post().uri("/api/campus/classes")
                .headers(h -> h.setBearerAuth(jeton("admin-b")))
                .header("X-Institution-Id", institutionB.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("nom", "Classe Matière Seule Brouillon", "anneeAcademique", "2026-2027", "matiereId", matiereB))
                .exchange()
                .expectStatus().is4xxClientError();

        // Création d'une classe avec matiereId SEUL (sans programmeId explicite) -> déduit et enregistre progA
        Map<?, ?> classeMatiereSeule = client.post().uri("/api/campus/classes")
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("nom", "M1 GL - Systèmes Réactifs", "anneeAcademique", "2026-2027", "matiereId", matiereA))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody();
        assertThat(classeMatiereSeule.get("programmeId")).isEqualTo(progA);
        String classeA = classeMatiereSeule.get("id").toString();

        // Ajout d'un étudiant non inscrit au programme -> refusé (422) même quand la classe a été créée par matière seule
        client.post().uri("/api/campus/classes/{classeId}/membres", classeA)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("utilisateurId", "etudiant-a2", "role", "ETUDIANT"))
                .exchange()
                .expectStatus().is4xxClientError();

        // Ajout valide de formateur-a1 et etudiant-a1 (qui est inscrit activement à progA)
        client.post().uri("/api/campus/classes/{classeId}/membres", classeA)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("utilisateurId", "formateur-a1", "role", "FORMATEUR"))
                .exchange()
                .expectStatus().isCreated();

        client.post().uri("/api/campus/classes/{classeId}/membres", classeA)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("utilisateurId", "etudiant-a1", "role", "ETUDIANT"))
                .exchange()
                .expectStatus().isCreated();

        // 6. Un formateur non affecté (formateur-a2) ne voit pas la classe et est refusé en consultation/édition
        Map<?, ?> classesFormateurA2 = client.get().uri("/api/campus/classes")
                .headers(h -> h.setBearerAuth(jeton("formateur-a2")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class).returnResult().getResponseBody();
        assertThat((List<?>) classesFormateurA2.get("elements")).isEmpty();

        client.get().uri("/api/campus/classes/{id}", classeA)
                .headers(h -> h.setBearerAuth(jeton("formateur-a2")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isForbidden();

        client.get().uri("/api/campus/classes/{id}/membres", classeA)
                .headers(h -> h.setBearerAuth(jeton("formateur-a2")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isForbidden();

        client.post().uri("/api/campus/classes/{classeId}/ressources", classeA)
                .headers(h -> h.setBearerAuth(jeton("formateur-a2")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("titre", "Ressource non autorisée", "type", "FICHE_DE_COURS"))
                .exchange()
                .expectStatus().isForbidden();

        // Point 4 : validation du fichierId via M9 (GererFichiersUseCase)
        client.post().uri("/api/campus/classes/{classeId}/ressources", classeA)
                .headers(h -> h.setBearerAuth(jeton("formateur-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("titre", "Fichier mal formé", "type", "FICHE_DE_COURS", "fichierId", "pas-un-uuid"))
                .exchange()
                .expectStatus().isBadRequest();

        client.post().uri("/api/campus/classes/{classeId}/ressources", classeA)
                .headers(h -> h.setBearerAuth(jeton("formateur-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("titre", "Fichier inconnu", "type", "FICHE_DE_COURS", "fichierId", UUID.randomUUID().toString()))
                .exchange()
                .expectStatus().isNotFound();

        UUID fichierValideId = insererFichierPlateforme(institutionA, "formateur-a1");

        // 7. formateur-a1 dépose une ressource (BROUILLON) avec type FICHE_DE_COURS et un fichierId validé par M9
        String ressourceId = client.post().uri("/api/campus/classes/{classeId}/ressources", classeA)
                .headers(h -> h.setBearerAuth(jeton("formateur-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("titre", "Support Cours 1", "type", "FICHE_DE_COURS", "fichierId", fichierValideId.toString()))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();

        // 8. Droits étudiant (CU18) :
        // etudiant-a1 (membre) ne voit pas la ressource tant qu'elle est en BROUILLON
        Map<?, ?> ressourcesAvantPub = client.get().uri("/api/campus/classes/{classeId}/ressources", classeA)
                .headers(h -> h.setBearerAuth(jeton("etudiant-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class).returnResult().getResponseBody();
        assertThat((List<?>) ressourcesAvantPub.get("elements")).isEmpty();

        // Point 3 : publication via PATCH …/publication -> notification réelle M9 pour etudiant-a1 uniquement
        client.patch().uri("/api/campus/classes/{classeId}/ressources/{ressourceId}/publication", classeA, ressourceId)
                .headers(h -> h.setBearerAuth(jeton("formateur-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isOk();

        assertThat(destinatairesNotifiesM9(institutionA)).containsExactly("etudiant-a1");

        // Test titre long (200 caractères) : la publication réussit et notifie sans dépasser la limite de 180 caractères du titre M9
        String titreLong = "A".repeat(200);
        String ressourceLongId = client.post().uri("/api/campus/classes/{classeId}/ressources", classeA)
                .headers(h -> h.setBearerAuth(jeton("formateur-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("titre", titreLong, "type", "FICHE_DE_COURS"))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();

        client.patch().uri("/api/campus/classes/{classeId}/ressources/{ressourceId}/publication", classeA, ressourceLongId)
                .headers(h -> h.setBearerAuth(jeton("formateur-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isOk();

        assertThat(destinatairesNotifiesM9(institutionA)).containsExactly("etudiant-a1", "etudiant-a1");

        Map<?, ?> ressourcesApresPub = client.get().uri("/api/campus/classes/{classeId}/ressources", classeA)
                .headers(h -> h.setBearerAuth(jeton("etudiant-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class).returnResult().getResponseBody();
        assertThat((List<?>) ressourcesApresPub.get("elements")).hasSize(2);

        // 9. Suspension : ferme l'accès aux classes/ressources, masque la classe ET publie campus.inscription.suspendue
        client.patch().uri("/api/campus/inscriptions/{id}/etat", inscriptionId)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("etat", "SUSPENDUE"))
                .exchange()
                .expectStatus().isOk();

        assertThat(typesEvenementsPublies(institutionA))
                .containsExactly("campus.inscription.creee", "campus.inscription.suspendue");

        client.get().uri("/api/campus/classes/{id}", classeA)
                .headers(h -> h.setBearerAuth(jeton("etudiant-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isForbidden();

        client.get().uri("/api/campus/classes/{classeId}/ressources", classeA)
                .headers(h -> h.setBearerAuth(jeton("etudiant-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isForbidden();

        Map<?, ?> classesEtudiantSuspendu = client.get().uri("/api/campus/classes")
                .headers(h -> h.setBearerAuth(jeton("etudiant-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class).returnResult().getResponseBody();
        assertThat((List<?>) classesEtudiantSuspendu.get("elements")).isEmpty();

        // Publication d'une 3e ressource pendant la suspension -> etudiant-a1 suspendu n'est pas notifié
        String ressourceId3 = client.post().uri("/api/campus/classes/{classeId}/ressources", classeA)
                .headers(h -> h.setBearerAuth(jeton("formateur-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("titre", "Support Cours 3", "type", "FICHE_DE_COURS"))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();

        client.patch().uri("/api/campus/classes/{classeId}/ressources/{ressourceId}/publication", classeA, ressourceId3)
                .headers(h -> h.setBearerAuth(jeton("formateur-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isOk();

        assertThat(destinatairesNotifiesM9(institutionA)).hasSize(2);

        // Réactivation : l'accès revient immédiatement, la classe réapparaît ET publie campus.inscription.reactivee
        client.patch().uri("/api/campus/inscriptions/{id}/etat", inscriptionId)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("etat", "ACTIVE"))
                .exchange()
                .expectStatus().isOk();

        assertThat(typesEvenementsPublies(institutionA))
                .containsExactly("campus.inscription.creee", "campus.inscription.suspendue", "campus.inscription.reactivee");

        client.get().uri("/api/campus/classes/{id}", classeA)
                .headers(h -> h.setBearerAuth(jeton("etudiant-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isOk();

        Map<?, ?> classesEtudiantReactive = client.get().uri("/api/campus/classes")
                .headers(h -> h.setBearerAuth(jeton("etudiant-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class).returnResult().getResponseBody();
        assertThat((List<?>) classesEtudiantReactive.get("elements")).hasSize(1);

        // 10. Désinscription (ANNULEE) ferme définitivement l'accès ET publie campus.inscription.retiree
        client.patch().uri("/api/campus/inscriptions/{id}/etat", inscriptionId)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("etat", "ANNULEE"))
                .exchange()
                .expectStatus().isOk();

        assertThat(typesEvenementsPublies(institutionA))
                .containsExactly(
                        "campus.inscription.creee",
                        "campus.inscription.suspendue",
                        "campus.inscription.reactivee",
                        "campus.inscription.retiree");

        // Transition depuis ANNULEE interdite
        client.patch().uri("/api/campus/inscriptions/{id}/etat", inscriptionId)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("etat", "ACTIVE"))
                .exchange()
                .expectStatus().is4xxClientError();

        // etudiant-a1 n'a plus accès à la classe ni aux ressources
        client.get().uri("/api/campus/classes/{id}", classeA)
                .headers(h -> h.setBearerAuth(jeton("etudiant-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isForbidden();

        client.get().uri("/api/campus/classes/{classeId}/ressources", classeA)
                .headers(h -> h.setBearerAuth(jeton("etudiant-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isForbidden();

        // Point 5 : réinscription possible après annulation (crée une NOUVELLE inscription avec un nouvel ID)
        Map<?, ?> reinscription = client.post().uri("/api/campus/inscriptions")
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("etudiantId", "etudiant-a1", "programmeId", progA))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody();
        assertThat(reinscription.get("id")).isNotEqualTo(inscriptionId);
        assertThat(reinscription.get("etat")).isEqualTo("ACTIVE");

        assertThat(typesEvenementsPublies(institutionA))
                .containsExactly(
                        "campus.inscription.creee",
                        "campus.inscription.suspendue",
                        "campus.inscription.reactivee",
                        "campus.inscription.retiree",
                        "campus.inscription.creee");
    }

    private UUID insererFichierPlateforme(UUID institutionId, String proprietaireId) {
        UUID id = UUID.randomUUID();
        baseDeDonnees.sql("""
                INSERT INTO plateforme_fichier
                (id, kernel_file_id, institution_id, proprietaire_id, usage, nom, type_mime, taille_octets, cree_le)
                VALUES (:id, :kfid, :inst, :prop, 'RESSOURCE_CAMPUS', 'cours1.pdf', 'application/pdf', 1024, :creeLe)
                """)
                .bind("id", id)
                .bind("kfid", "kernel-" + id)
                .bind("inst", institutionId)
                .bind("prop", proprietaireId)
                .bind("creeLe", Instant.now())
                .fetch()
                .rowsUpdated()
                .block();
        return id;
    }

    private List<String> destinatairesNotifiesM9(UUID institutionId) {
        return baseDeDonnees.sql("""
                SELECT destinataire_id FROM plateforme_notification
                WHERE institution_id = :inst AND modele = 'RESSOURCE_DISPONIBLE'
                ORDER BY cree_le ASC
                """)
                .bind("inst", institutionId)
                .map((row, meta) -> row.get("destinataire_id", String.class))
                .all()
                .collectList()
                .block();
    }

    private List<String> typesEvenementsPublies(UUID institutionId) {
        return baseDeDonnees.sql("SELECT type FROM socle_evenement_sortant WHERE institution_id = :inst ORDER BY cree_le ASC")
                .bind("inst", institutionId)
                .map((row, meta) -> row.get("type", String.class))
                .all()
                .collectList()
                .block();
    }

    private static String jeton(String utilisateur) {
        try {
            Instant maintenant = Instant.now();
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer("kernel-core")
                    .subject(utilisateur)
                    .issueTime(Date.from(maintenant))
                    .expirationTime(Date.from(maintenant.plusSeconds(600)))
                    .claim("tenantId", TENANT)
                    .claim("preferredUsername", utilisateur)
                    .claim("email", utilisateur + "@campus.test")
                    .claim("permissions", List.of())
                    .build();
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(CLE.getKeyID()).build(), claims);
            jwt.sign(new RSASSASigner(CLE));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static RSAKey genererCle() {
        try {
            return new RSAKeyGenerator(2048).keyID("cle-campus-test").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}