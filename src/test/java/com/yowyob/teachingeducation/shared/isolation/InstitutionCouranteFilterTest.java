package com.yowyob.teachingeducation.shared.isolation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/** Vérifie le passage propre et normalisé de l'en-tête {@code X-Institution-Id} (RNF-06). */
class InstitutionCouranteFilterTest {

    private final InstitutionCouranteFilter filtre = new InstitutionCouranteFilter();

    @Test
    void placeInstitutionDemandeeEtNettoieLesEspaces() {
        MockServerWebExchange echange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/campus/classes")
                        .header(InstitutionCouranteFilter.EN_TETE, "  inst-123  ")
                        .build());
        AtomicReference<String> capture = new AtomicReference<>();
        WebFilterChain chaine = ex -> Mono.deferContextual(ctx -> {
            capture.set(ctx.getOrDefault(InstitutionCouranteFilter.CLE_CONTEXTE, null));
            return Mono.empty();
        });

        StepVerifier.create(filtre.filter(echange, chaine)).verifyComplete();
        assertThat(capture.get()).isEqualTo("inst-123");
    }

    @Test
    void ignoreUnEnTeteAbsentOuVide() {
        MockServerWebExchange echangeAbsent = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/moi").build());
        MockServerWebExchange echangeVide = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/moi")
                        .header(InstitutionCouranteFilter.EN_TETE, "   ")
                        .build());
        AtomicReference<Boolean> present = new AtomicReference<>(true);
        WebFilterChain chaine = ex -> Mono.deferContextual(ctx -> {
            present.set(ctx.hasKey(InstitutionCouranteFilter.CLE_CONTEXTE));
            return Mono.empty();
        });

        StepVerifier.create(filtre.filter(echangeAbsent, chaine)).verifyComplete();
        assertThat(present.get()).isFalse();

        present.set(true);
        StepVerifier.create(filtre.filter(echangeVide, chaine)).verifyComplete();
        assertThat(present.get()).isFalse();
    }
}
