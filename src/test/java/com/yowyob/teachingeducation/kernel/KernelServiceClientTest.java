package com.yowyob.teachingeducation.kernel;

import static org.assertj.core.api.Assertions.assertThat;

import com.yowyob.teachingeducation.shared.web.CorrelationIdFilter;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/** Le client est testé sans réseau : un faux Kernel répond à la place du vrai. */
class KernelServiceClientTest {

    private final List<ClientRequest> requetes = new CopyOnWriteArrayList<>();

    private KernelServiceClient client(HttpStatus... reponses) {
        AtomicInteger rang = new AtomicInteger();
        ExchangeFunction fauxKernel = requete -> {
            requetes.add(requete);
            HttpStatus statut = reponses[Math.min(rang.getAndIncrement(), reponses.length - 1)];
            return Mono.just(ClientResponse.create(statut).header("Content-Type", "application/json")
                    .body("{\"ok\":" + statut.is2xxSuccessful() + "}").build());
        };
        KernelClientProperties proprietes = new KernelClientProperties("http://kernel.test", "client", "cle", "tenant");
        WebClient webClient = new KernelWebClientConfiguration().kernelWebClient(proprietes)
                .mutate().exchangeFunction(fauxKernel).build();
        return new OrganizationKernelClient(webClient);
    }

    @Test
    void leCheminEstResoluParRapportAuPrefixeDuCore() {
        KernelServiceClient client = client(HttpStatus.OK);
        assertThat(client.resoudre(null)).isEqualTo("/api/organizations");
        assertThat(client.resoudre("/42/members")).isEqualTo("/api/organizations/42/members");
        assertThat(client.resoudre("42")).isEqualTo("/api/organizations/42");
        assertThat(client.resoudre("/api/employees/invite")).isEqualTo("/api/employees/invite");
    }

    @Test
    void lIdentiteDeLApplicationEstToujoursEnvoyee() {
        StepVerifier.create(client(HttpStatus.OK).get("/1")).expectNext("{\"ok\":true}").verifyComplete();

        ClientRequest envoyee = requetes.getFirst();
        assertThat(envoyee.headers().getFirst("X-Client-Id")).isEqualTo("client");
        assertThat(envoyee.headers().getFirst("X-Api-Key")).isEqualTo("cle");
        assertThat(envoyee.headers().getFirst("X-Tenant-Id")).isEqualTo("tenant");
        assertThat(envoyee.headers().containsHeader("Authorization")).isFalse();
    }

    @Test
    void unAppelPourUnUtilisateurTransmetSonJetonEtSonOrganisation() {
        KernelAppel appel = KernelAppel.utilisateur("jeton-123", "org-7");

        StepVerifier.create(client(HttpStatus.OK).patch("/1", "{}", appel)).expectNextCount(1).verifyComplete();

        ClientRequest envoyee = requetes.getFirst();
        assertThat(envoyee.method().name()).isEqualTo("PATCH");
        assertThat(envoyee.headers().getFirst("Authorization")).isEqualTo("Bearer jeton-123");
        assertThat(envoyee.headers().getFirst("X-Organization-Id")).isEqualTo("org-7");
    }

    @Test
    void lIdentifiantDeCorrelationEstRecopie() {
        StepVerifier.create(client(HttpStatus.OK).get("/1")
                        .contextWrite(c -> c.put(CorrelationIdFilter.CLE_CONTEXTE, "corr-abcdef12")))
                .expectNextCount(1).verifyComplete();

        assertThat(requetes.getFirst().headers().getFirst("X-Correlation-Id")).isEqualTo("corr-abcdef12");
    }

    @Test
    void uneLectureEstRetenteeSurUneErreurPassagere() {
        StepVerifier.create(client(HttpStatus.SERVICE_UNAVAILABLE, HttpStatus.OK).get("/1"))
                .expectNext("{\"ok\":true}").verifyComplete();

        assertThat(requetes).hasSize(2);
    }

    @Test
    void uneCreationNEstJamaisRejouee() {
        StepVerifier.create(client(HttpStatus.SERVICE_UNAVAILABLE, HttpStatus.OK).post("", "{}"))
                .expectErrorSatisfies(e -> assertThat(((KernelApiException) e).status()).isEqualTo(503))
                .verify();

        assertThat(requetes).hasSize(1);
    }

    @Test
    void uneErreurDefinitiveNEstPasRetenteeEtGardeSonStatut() {
        StepVerifier.create(client(HttpStatus.NOT_FOUND).get("/1"))
                .expectErrorSatisfies(e -> {
                    assertThat(e).isInstanceOf(KernelApiException.class);
                    assertThat(((KernelApiException) e).status()).isEqualTo(404);
                })
                .verify();

        assertThat(requetes).hasSize(1);
    }

    @Test
    void lesTentativesSontBornees() {
        StepVerifier.create(client(HttpStatus.BAD_GATEWAY).delete("/1"))
                .expectErrorSatisfies(e -> assertThat(((KernelApiException) e).status()).isEqualTo(502))
                .verify();

        assertThat(requetes).hasSize(1 + KernelServiceClient.TENTATIVES);
    }

    @Test
    void lEnveloppeDuKernelEstOuverte() {
        String enveloppe = "{\"success\":true,\"data\":{\"id\":\"42\",\"url\":\"https://f\"},"
                + "\"message\":\"ok\",\"errorCode\":null}";
        StepVerifier.create(KernelServiceClient.ouvrir(enveloppe, java.util.Map.class))
                .assertNext(m -> assertThat(m).containsEntry("id", "42").containsEntry("url", "https://f"))
                .verifyComplete();
        StepVerifier.create(KernelServiceClient.ouvrir(enveloppe, String.class))
                .expectNext("{\"id\":\"42\",\"url\":\"https://f\"}").verifyComplete();
    }

    @Test
    void uneReponseSansEnveloppeEstRendueTelleQuelle() {
        StepVerifier.create(KernelServiceClient.ouvrir("{\"id\":\"7\"}", java.util.Map.class))
                .assertNext(m -> assertThat(m).containsEntry("id", "7")).verifyComplete();
        StepVerifier.create(KernelServiceClient.ouvrir("pas du json", String.class))
                .expectNext("pas du json").verifyComplete();
    }

    @Test
    void desDonneesVidesDonnentUnMonoVide() {
        StepVerifier.create(KernelServiceClient.ouvrir("{\"success\":true,\"data\":null}", java.util.Map.class))
                .verifyComplete();
        StepVerifier.create(KernelServiceClient.ouvrir("", java.util.Map.class)).verifyComplete();
    }

    @Test
    void unEchecAnnonceDansLEnveloppeDevientUneErreur() {
        StepVerifier.create(KernelServiceClient.ouvrir(
                        "{\"success\":false,\"data\":null,\"errorCode\":\"X_REFUS\"}", java.util.Map.class))
                .expectErrorSatisfies(e -> {
                    assertThat(e).isInstanceOf(KernelApiException.class);
                    assertThat(((KernelApiException) e).code()).isEqualTo("X_REFUS");
                })
                .verify();
    }

    @Test
    void leCodeDErreurDuKernelEstConserve() {
        ExchangeFunction fauxKernel = requete -> Mono.just(ClientResponse.create(HttpStatus.BAD_REQUEST)
                .header("Content-Type", "application/json")
                .body("{\"success\":false,\"data\":null,\"message\":\"Tenant requis\",\"errorCode\":\"TENANT_REQUIRED\"}")
                .build());
        KernelClientProperties proprietes = new KernelClientProperties("http://kernel.test", "client", "cle", "tenant");
        WebClient webClient = new KernelWebClientConfiguration().kernelWebClient(proprietes)
                .mutate().exchangeFunction(fauxKernel).build();

        StepVerifier.create(new OrganizationKernelClient(webClient).post("", "{}"))
                .expectErrorSatisfies(e -> {
                    assertThat(((KernelApiException) e).status()).isEqualTo(400);
                    assertThat(((KernelApiException) e).code()).isEqualTo("TENANT_REQUIRED");
                })
                .verify();
    }
}
