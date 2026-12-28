package com.yowyob.teachingeducation.plateforme.adapter.out.kernel;

import static org.assertj.core.api.Assertions.assertThat;

import com.yowyob.teachingeducation.kernel.FileKernelClient;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.plateforme.application.port.out.MetadonneesFichier;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

class StockageFichiersKernelTest {

    private static final String FICHIER = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
    private static final String PROPRIO = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb";
    private static final String ORGANISATION = "cccccccc-cccc-cccc-cccc-cccccccccccc";

    /** Réponse réelle de GET /api/files/{id}/metadata (Kernel de développement, enveloppe ouverte ensuite). */
    private static final String METADONNEES = """
            {"id":"%s","organizationId":"%s","uploadedByUserId":"%s","fileName":"diplome.pdf",\
            "contentType":"application/pdf","size":2048,"documentType":"JUSTIFICATIF",\
            "analysisStatus":"CLEAN","visibility":"PRIVATE"}
            """.formatted(FICHIER, ORGANISATION, PROPRIO);

    @Test
    void metadonneesLitLesChampsReelsDuKernel() throws Exception {
        try (FauxKernelHttp kernel = new FauxKernelHttp(appel -> FauxKernelHttp.enveloppe(METADONNEES))) {
            StockageFichiersKernel stockage = new StockageFichiersKernel(new FileKernelClient(kernel.webClient()));

            StepVerifier.create(stockage.metadonnees(FICHIER, KernelAppel.application()))
                    .assertNext(meta -> {
                        assertThat(meta).isEqualTo(new MetadonneesFichier(
                                FICHIER, PROPRIO, ORGANISATION, "application/pdf", 2048));
                    })
                    .verifyComplete();

            assertThat(kernel.appels()).singleElement().satisfies(appel -> {
                assertThat(appel.methode()).isEqualTo("GET");
                assertThat(appel.chemin()).isEqualTo("/api/files/" + FICHIER + "/metadata");
            });
        }
    }

    @Test
    void lienSigneNEnvoiePasDeDureeEtLitUrl() throws Exception {
        try (FauxKernelHttp kernel = new FauxKernelHttp(appel -> FauxKernelHttp.enveloppe(
                "{\"url\":\"https://kernel-core-dev.yowyob.com/api/files/" + FICHIER + "/content?sig=abc\"}"))) {
            StockageFichiersKernel stockage = new StockageFichiersKernel(new FileKernelClient(kernel.webClient()));

            StepVerifier.create(stockage.lienSigne(FICHIER, Duration.ofMinutes(5), KernelAppel.application()))
                    .expectNext("https://kernel-core-dev.yowyob.com/api/files/" + FICHIER + "/content?sig=abc")
                    .verifyComplete();

            assertThat(kernel.appels()).singleElement().satisfies(appel -> {
                assertThat(appel.methode()).isEqualTo("GET");
                assertThat(appel.chemin()).isEqualTo("/api/files/" + FICHIER + "/signed-url");
                assertThat(appel.query()).isNull();
            });
        }
    }
}
