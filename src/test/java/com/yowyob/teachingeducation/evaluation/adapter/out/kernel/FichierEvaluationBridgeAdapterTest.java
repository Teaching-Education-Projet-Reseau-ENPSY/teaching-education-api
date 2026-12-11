package com.yowyob.teachingeducation.evaluation.adapter.out.kernel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** Réponses du core FILE telles que décrites par la spécification OpenAPI du Kernel (enveloppe {@code data}). */
class FichierEvaluationBridgeAdapterTest {

    @Test
    void lIdentifiantVientDeData() {
        Map<?, ?> reponse = Map.of("success", true, "data", Map.of("id", "3f1c6b0e", "fileName", "b.pdf"));

        assertThat(FichierEvaluationBridgeAdapter.identifiantDepuis(reponse)).isEqualTo("3f1c6b0e");
    }

    @Test
    void uneReponseSansEnveloppeResteAcceptee() {
        assertThat(FichierEvaluationBridgeAdapter.identifiantDepuis(Map.of("id", "abc"))).isEqualTo("abc");
    }

    @Test
    void unRefusDuCoreFileEstRemonte() {
        Map<?, ?> refus = Map.of("success", false, "errorCode", "FILE_REJECTED");

        assertThatThrownBy(() -> FichierEvaluationBridgeAdapter.identifiantDepuis(refus))
                .hasMessageContaining("FILE_REJECTED");
    }

    @Test
    void uneReponseSansIdentifiantEstRefusee() {
        assertThatThrownBy(() -> FichierEvaluationBridgeAdapter.identifiantDepuis(Map.of("success", true, "data", Map.of())))
                .hasMessageContaining("identifiant");
    }
}
