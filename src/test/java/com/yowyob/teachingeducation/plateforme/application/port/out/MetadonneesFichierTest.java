package com.yowyob.teachingeducation.plateforme.application.port.out;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class MetadonneesFichierTest {

    @Test
    void deLitUploadedByUserIdContentTypeEtOrganizationId() {
        MetadonneesFichier meta = MetadonneesFichier.de(Map.of(
                "id", "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
                "organizationId", "cccccccc-cccc-cccc-cccc-cccccccccccc",
                "uploadedByUserId", "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb",
                "fileName", "diplome.pdf",
                "contentType", "application/pdf",
                "size", 2048));

        assertThat(meta.id()).isEqualTo("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        assertThat(meta.proprietaireId()).isEqualTo("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
        assertThat(meta.organizationId()).isEqualTo("cccccccc-cccc-cccc-cccc-cccccccccccc");
        assertThat(meta.typeMime()).isEqualTo("application/pdf");
        assertThat(meta.tailleOctets()).isEqualTo(2048);
    }
}
