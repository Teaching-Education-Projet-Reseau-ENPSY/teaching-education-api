package com.yowyob.teachingeducation.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.yowyob.teachingeducation.shared.web.ApiExceptionHandler;
import com.yowyob.teachingeducation.shared.web.ContrainteUnicite;
import com.yowyob.teachingeducation.shared.web.ErreurApi;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import reactor.core.publisher.Mono;

/**
 * Doublons sur une vraie base : la violation d'une contrainte d'unicité devient un 409 (et non un
 * 500), avec le code déclaré par le module pour cette contrainte, ou DEJA_EXISTANT à défaut.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
    "teaching.evenements.relais-actif=false",
    "spring.task.scheduling.enabled=false"
})
class ContraintesUniciteIntegrationTest {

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
    static class Declarations {

        /** Comme le ferait M3 pour le code d'institution. */
        @Bean
        ContrainteUnicite codeUnique() {
            return new ContrainteUnicite("uk_test_doublon_code", "CODE_DEJA_UTILISE", "Ce code est déjà utilisé.");
        }
    }

    @Autowired
    DatabaseClient base;

    @Autowired
    ApiExceptionHandler gestionnaire;

    @BeforeEach
    void table() {
        base.sql("""
                CREATE TABLE IF NOT EXISTS test_doublon (
                    id uuid PRIMARY KEY,
                    code varchar(30) NOT NULL CONSTRAINT uk_test_doublon_code UNIQUE,
                    email varchar(100) NOT NULL CONSTRAINT uk_test_doublon_email UNIQUE)
                """).then().block();
        base.sql("TRUNCATE test_doublon").then().block();
    }

    private Mono<Void> inserer(String code, String email) {
        return base.sql("INSERT INTO test_doublon (id, code, email) VALUES (:id, :code, :email)")
                .bind("id", UUID.randomUUID()).bind("code", code).bind("email", email)
                .then();
    }

    /** Insère deux fois et renvoie l'erreur de la seconde insertion, telle que la voit un service. */
    private Throwable doublon(String code1, String email1, String code2, String email2) {
        inserer(code1, email1).block();
        return inserer(code2, email2).then(Mono.<Throwable>empty())
                .onErrorResume(Mono::just)
                .block();
    }

    @Test
    void laViolationDUniciteEstTraduiteParSpring() {
        Throwable erreur = doublon("ENSP", "a@ensp.cm", "ENSP", "b@ensp.cm");

        assertThat(erreur).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void contrainteDeclareeParUnModule409AvecSonCode() {
        Throwable erreur = doublon("ENSP", "a@ensp.cm", "ENSP", "b@ensp.cm");

        ResponseEntity<ErreurApi> reponse = gestionnaire.doublon((DuplicateKeyException) erreur, null).block();

        assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(reponse.getBody().code()).isEqualTo("CODE_DEJA_UTILISE");
        assertThat(reponse.getBody().message()).isEqualTo("Ce code est déjà utilisé.");
    }

    @Test
    void contrainteNonDeclaree409DejaExistantSansDetailInterne() {
        Throwable erreur = doublon("ENSP", "a@ensp.cm", "UY1", "a@ensp.cm");

        ResponseEntity<ErreurApi> reponse = gestionnaire.doublon((DuplicateKeyException) erreur, null).block();

        assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(reponse.getBody().code()).isEqualTo("DEJA_EXISTANT");
        assertThat(reponse.getBody().message()).doesNotContain("uk_test_doublon_email").doesNotContain("a@ensp.cm");
    }
}
