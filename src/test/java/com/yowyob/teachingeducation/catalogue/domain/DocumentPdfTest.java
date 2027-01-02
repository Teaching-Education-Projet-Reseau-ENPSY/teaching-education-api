package com.yowyob.teachingeducation.catalogue.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * La vérification publique régénère le PDF : un gabarit publié ne doit jamais changer, sinon tous les
 * documents déjà délivrés paraîtraient « altérés ». Si ce test échoue, ne changez pas l'empreinte
 * attendue : ajoutez un gabarit (DocumentPdf.GABARIT_ACTUEL + 1) et gardez l'ancien.
 */
class DocumentPdfTest {

    private static final String EMPREINTE_GABARIT_1 = "4f75fe858b7fbfcf6d6c3953019e1edb742aac23b354f55733c9b27b8ddd578b";
    private static final String EMPREINTE_GABARIT_2 = "1b01fccc11946ae1dd80e709da6dae796737cd81fda7570f21166117d077c0bf";

    @Test
    void leGabarit1EstFige() {
        assertThat(DocumentPdf.empreinte(DocumentPdf.generer(document(1)))).isEqualTo(EMPREINTE_GABARIT_1);
    }

    @Test
    void leGabarit2EstFigeEtDonneLaPageDuSiteWeb() {
        byte[] pdf = DocumentPdf.generer(document(2));
        assertThat(DocumentPdf.empreinte(pdf)).isEqualTo(EMPREINTE_GABARIT_2);
        assertThat(new String(pdf, StandardCharsets.ISO_8859_1))
                .contains("sur Teaching/Education, page /verifier/ABCDEFGHJKMNPQRSTVWX")
                .doesNotContain("/api/");
    }

    @Test
    void unDocumentEmisPrendLeGabaritActuelEtUnGabaritInconnuEstRefuse() {
        assertThat(DocumentCertification.nouveau(TypeDocument.ATTESTATION_SUIVI,
                new RegleCertification(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 1, true, false, null,
                        null, null, "admin", Instant.now(), 0L),
                "Réseaux", "etudiant", "Awa Ndiaye", null, EtatEmetteur.VERIFIEE, "admin", Instant.now()).gabarit())
                .isEqualTo(DocumentPdf.GABARIT_ACTUEL);
        assertThatThrownBy(() -> DocumentPdf.generer(document(99))).isInstanceOf(IllegalStateException.class);
    }

    private static DocumentCertification document(int gabarit) {
        return new DocumentCertification(UUID.fromString("00000000-0000-0000-0000-000000000001"), "ABCDEFGHJKMNPQRSTVWX",
                TypeDocument.CERTIFICAT_REUSSITE, UUID.fromString("00000000-0000-0000-0000-000000000002"), 3,
                "Réseaux et protocoles", UUID.fromString("00000000-0000-0000-0000-000000000003"), "etudiant-a",
                "Awa Ndiaye", new BigDecimal("14.50"), new BigDecimal("10.00"), EtatEmetteur.VERIFIEE,
                Instant.parse("2026-12-01T10:00:00Z"), "admin-a", EtatDocument.VALIDE, null, null, null, "", 0L,
                gabarit);
    }
}
