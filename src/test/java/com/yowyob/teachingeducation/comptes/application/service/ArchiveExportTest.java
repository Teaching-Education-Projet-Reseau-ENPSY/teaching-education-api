package com.yowyob.teachingeducation.comptes.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.yowyob.teachingeducation.comptes.domain.Consentement;
import com.yowyob.teachingeducation.comptes.domain.DocumentConsentement;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ArchiveExportTest {

    private static final Instant T0 = Instant.parse("2026-12-27T10:00:00Z");
    private final JsonMapper json = JsonMapper.builder().build();
    private final ArchiveExport archive = new ArchiveExport(json, Duration.ofDays(7));

    static Map<String, byte[]> lire(byte[] zip) throws IOException {
        Map<String, byte[]> fichiers = new LinkedHashMap<>();
        try (ZipInputStream entree = new ZipInputStream(new ByteArrayInputStream(zip), StandardCharsets.UTF_8)) {
            for (ZipEntry e = entree.getNextEntry(); e != null; e = entree.getNextEntry()) {
                fichiers.put(e.getName(), entree.readAllBytes());
            }
        }
        return fichiers;
    }

    @Test
    void lArchiveContientLeCompteLesConsentementsEtLesSectionsDesModules() throws IOException {
        Consentement c = new Consentement(UUID.randomUUID(), "u1", DocumentConsentement.POLITIQUE_CONFIDENTIALITE,
                "2026-12", T0);
        byte[] zip = archive.produire(new ArchiveExport.Compte("u1", "u1@exemple.cm", "awa", T0), List.of(c),
                Map.of("achats", List.of(Map.of("cours", "Algèbre"))));

        Map<String, byte[]> fichiers = lire(zip);
        assertThat(fichiers.keySet()).containsExactly("LISEZMOI.txt", "compte.json", "consentements.json", "achats.json");

        JsonNode compte = json.readTree(fichiers.get("compte.json"));
        assertThat(compte.get("id").asString()).isEqualTo("u1");
        assertThat(compte.get("email").asString()).isEqualTo("u1@exemple.cm");
        assertThat(compte.get("exporteLe").asString()).isEqualTo("2026-12-27T10:00:00Z");

        JsonNode consentements = json.readTree(fichiers.get("consentements.json"));
        assertThat(consentements.get(0).get("version").asString()).isEqualTo("2026-12");
        assertThat(consentements.get(0).has("utilisateurId")).isFalse();

        assertThat(json.readTree(fichiers.get("achats.json")).get(0).get("cours").asString()).isEqualTo("Algèbre");
        String lisezMoi = new String(fichiers.get("LISEZMOI.txt"), StandardCharsets.UTF_8);
        assertThat(lisezMoi).contains("achats.json", "Yowyob", "7 jours");
    }

    @Test
    void uneSectionAuNomInvalideOuReserveEstRefusee() {
        ArchiveExport.Compte compte = new ArchiveExport.Compte("u1", null, null, T0);
        assertThatThrownBy(() -> archive.produire(compte, List.of(), Map.of("../evasion", 1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> archive.produire(compte, List.of(), Map.of("compte", 1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
