package com.yowyob.teachingeducation.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ErreurApiTest {

    @Test
    void leJsonEstEchappeEtOmetLesChampsVides() {
        String json = ErreurApi.de(HttpStatus.BAD_REQUEST, "REQUETE_INVALIDE", "Le \"titre\"\nmanque",
                Map.of("titre", "obligatoire"), "/api/x", null).enJson();

        assertThat(json).startsWith("{\"success\":false,\"status\":400,\"error\":\"Bad Request\"")
                .contains("\"message\":\"Le \\\"titre\\\"\\nmanque\"")
                .contains("\"details\":{\"titre\":\"obligatoire\"}")
                .doesNotContain("correlationId");
    }

    @Test
    void laPaginationEstBornee() {
        assertThat(PageDemandee.de(null, null)).isEqualTo(new PageDemandee(0, PageDemandee.TAILLE_DEFAUT));
        assertThat(PageDemandee.de(2, 10).decalage()).isEqualTo(20);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> PageDemandee.de(0, PageDemandee.TAILLE_MAX + 1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
