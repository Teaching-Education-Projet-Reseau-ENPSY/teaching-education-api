package com.yowyob.teachingeducation.shared.securite;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/** Vérifie le refus immédiat des utilisateurs suspendus sur les routes protégées (CU51, K05b). */
class SuspensionFilterTest {

    private static ConsultationSuspensionsPort suspensions(java.util.function.Function<String, Mono<Boolean>> fn) {
        return new ConsultationSuspensionsPort() {
            @Override
            public Mono<Boolean> estActivementSuspendu(String utilisateurId) {
                return fn.apply(utilisateurId);
            }

            @Override
            public void invalider(String utilisateurId) {
            }
        };
    }

    @Test
    void refuseUtilisateurSuspenduEn403CompteSuspendu() {
        SuspensionFilter filtre = new SuspensionFilter(suspensions(id -> Mono.just("user-suspendu".equals(id))));
        MockServerWebExchange echange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/moi").build());
        AtomicBoolean appele = new AtomicBoolean(false);
        WebFilterChain chaine = ex -> {
            appele.set(true);
            return Mono.empty();
        };
        Jwt jwt = new Jwt("tok", Instant.now(), Instant.now().plusSeconds(300),
                Map.of("alg", "none"), Map.of("sub", "user-suspendu"));

        StepVerifier.create(filtre.filter(echange, chaine)
                .contextWrite(ReactiveSecurityContextHolder.withAuthentication(
                        new JwtAuthenticationToken(jwt, List.of()))))
                .verifyComplete();

        assertThat(appele.get()).isFalse();
        assertThat(echange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(echange.getResponse().getBodyAsString().block()).contains("COMPTE_SUSPENDU");
    }

    @Test
    void laissePasserLesRoutesPubliquesSansVerifierLaSuspension() {
        AtomicBoolean interroge = new AtomicBoolean(false);
        SuspensionFilter filtre = new SuspensionFilter(suspensions(id -> {
            interroge.set(true);
            return Mono.just(true);
        }));
        AtomicBoolean appele = new AtomicBoolean(false);
        WebFilterChain chaine = ex -> {
            appele.set(true);
            return Mono.empty();
        };

        for (String chemin : List.of("/api/public/catalogue/cours", "/actuator/health", "/v3/api-docs")) {
            appele.set(false);
            MockServerWebExchange echange = MockServerWebExchange.from(
                    MockServerHttpRequest.get(chemin).build());
            StepVerifier.create(filtre.filter(echange, chaine)).verifyComplete();
            assertThat(appele.get()).as("route publique %s", chemin).isTrue();
        }
        assertThat(interroge.get()).isFalse();
    }
}
