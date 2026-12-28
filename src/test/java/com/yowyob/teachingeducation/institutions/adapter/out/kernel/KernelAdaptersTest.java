package com.yowyob.teachingeducation.institutions.adapter.out.kernel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.institutions.domain.TypeInstitution;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.kernel.KernelClientProperties;
import com.yowyob.teachingeducation.kernel.KycKernelClient;
import com.yowyob.teachingeducation.kernel.OrganizationKernelClient;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class KernelAdaptersTest {

    @Test
    void organisationAdapterAppelleLesBonsEndpointsDuKernel() {
        List<ClientRequest> requetes = new CopyOnWriteArrayList<>();
        ExchangeFunction fauxKernel = requete -> {
            requetes.add(requete);
            return Mono.just(ClientResponse.create(HttpStatus.OK)
                    .header("Content-Type", "application/json")
                    .body("{\"id\":\"org-42\"}").build());
        };
        KernelClientProperties props = new KernelClientProperties("http://kernel.test", "client", "cle-secrete", "tenant");
        WebClient webClient = WebClient.builder().baseUrl("http://kernel.test").exchangeFunction(fauxKernel).build();
        OrganisationKernelAdapter adapter = new OrganisationKernelAdapter(new OrganizationKernelClient(webClient), props);

        Institution inst = Institution.inscrire(
                "ISL", "Cameroun", "ISL-DLA", TypeInstitution.ECOLE,
                "Pr A", "dir@isl.cm", "cni", List.of("doc.pdf"), true, "u1");

        assertThat(OrganisationKernelAdapter.corpsCreation(inst))
                .containsEntry("businessActorId", "u1")
                .containsEntry("code", "ISL-DLA")
                .containsEntry("service", "EDUCATION")
                .containsEntry("shortName", "ISL")
                .containsEntry("longName", "ISL")
                .containsEntry("email", "dir@isl.cm");

        StepVerifier.create(adapter.creerOrganisation(inst, KernelAppel.utilisateur("jwt-1", null)))
                .expectNext("org-42")
                .verifyComplete();

        adapter.approuver("org-42").block();
        adapter.refuser("org-42", "Incomplet").block();
        adapter.suspendre("org-42", "Audit").block();
        adapter.retablir("org-42").block();
        adapter.fermer("org-42", "Révocation").block();

        assertThat(requetes).extracting(r -> r.url().getPath()).containsExactly(
                "/api/organizations",
                "/api/organizations/org-42/approve",
                "/api/organizations/org-42/reject",
                "/api/organizations/org-42/suspend",
                "/api/organizations/org-42/reopen",
                "/api/organizations/org-42/close");
    }

    @Test
    void organisationAdapterRefuseUnBusinessActorManquant() {
        assertThatThrownBy(() -> OrganisationKernelAdapter.corpsCreation(
                null, "ISL-DLA", "ISL", "dir@isl.cm"))
                .isInstanceOfSatisfying(com.yowyob.teachingeducation.shared.web.Erreurs.RegleMetier.class,
                        erreur -> assertThat(erreur.code()).isEqualTo("ORGANISATION_INCOMPLETE"));

        assertThat(OrganisationKernelAdapter.corpsCreation(
                "actor-1", "ISL-DLA", "ISL", " "))
                .doesNotContainKey("email");
    }

    @Test
    void kycAdapterVerifieIdentiteEtIgnoreSiCleAbsente() {
        KernelClientProperties sansCle = new KernelClientProperties("http://kernel.test", "client", "", "tenant");
        WebClient webClientVide = WebClient.builder().baseUrl("http://kernel.test").build();
        KycKernelAdapter inactif = new KycKernelAdapter(new KycKernelClient(webClientVide), sansCle);

        StepVerifier.create(inactif.verifierIdentite("Pr A", "cni-1", KernelAppel.application()))
                .expectNext(false)
                .verifyComplete();

        ExchangeFunction fauxKernel = requete -> Mono.just(ClientResponse.create(HttpStatus.OK)
                .header("Content-Type", "application/json")
                .body("{\"verified\":true}").build());
        KernelClientProperties avecCle = new KernelClientProperties("http://kernel.test", "client", "cle", "tenant");
        WebClient webClient = WebClient.builder().baseUrl("http://kernel.test").exchangeFunction(fauxKernel).build();
        KycKernelAdapter actif = new KycKernelAdapter(new KycKernelClient(webClient), avecCle);

        StepVerifier.create(actif.verifierIdentite("Pr A", "cni-1", KernelAppel.application()))
                .expectNext(true)
                .verifyComplete();
    }
}
