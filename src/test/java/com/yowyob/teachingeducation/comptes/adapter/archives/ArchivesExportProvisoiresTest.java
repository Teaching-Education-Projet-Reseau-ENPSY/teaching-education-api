package com.yowyob.teachingeducation.comptes.adapter.archives;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.yowyob.teachingeducation.comptes.application.port.in.ExporterDonneesUseCase.Lien;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

/**
 * Liens signés provisoires. Les cas refusés ne lisent jamais la base (DatabaseClient nul) ; la lecture
 * d'une archive par un lien valide est couverte par ComptesIntegrationTest.
 */
class ArchivesExportProvisoiresTest {

    private static final Instant T0 = Instant.parse("2026-12-27T10:00:00Z");
    private static final byte[] CLE = "cle-de-test-assez-longue-pour-hmac".getBytes(StandardCharsets.UTF_8);
    private static final Pattern PARAMETRES = Pattern.compile("expire=(\\d+)&signature=([A-Za-z0-9_-]+)$");

    private final UUID export = UUID.randomUUID();

    private static ArchivesExportProvisoires a(Instant maintenant, byte[] cle) {
        return new ArchivesExportProvisoires(null, cle, Clock.fixed(maintenant, ZoneOffset.UTC));
    }

    @Test
    void unSecretDe32OctetsEstAccepteDansTousLesProfils() {
        String secret = "x".repeat(ArchivesExportProvisoires.OCTETS_MIN);
        assertThat(ArchivesExportProvisoires.cle(secret, "prod")).hasSize(32);
        assertThat(ArchivesExportProvisoires.cle(secret)).hasSize(32);
    }

    @Test
    void unSecretTropCourtEstRefuseMemeEnDeveloppement() {
        assertThatThrownBy(() -> ArchivesExportProvisoires.cle("court-mais-secret", "local"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("trop court")
                .hasMessageNotContaining("court-mais-secret");
    }

    @Test
    void sansSecretLeDemarrageEstRefuseHorsDesProfilsDeDeveloppement() {
        for (String[] profils : new String[][] {{}, {"prod"}, {"staging", "kubernetes"}}) {
            assertThatThrownBy(() -> ArchivesExportProvisoires.cle("", profils))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("TEACHING_COMPTES_EXPORTS_SECRET est obligatoire");
        }
        assertThatThrownBy(() -> ArchivesExportProvisoires.cle(null)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void sansSecretUneCleAleatoireEstTireeEnLocalDevOuTest() {
        for (String profil : new String[] {"local", "dev", "test"}) {
            assertThat(ArchivesExportProvisoires.cle("  ", profil)).hasSize(32);
        }
        assertThat(ArchivesExportProvisoires.cle("", "test")).isNotEqualTo(ArchivesExportProvisoires.cle("", "test"));
    }

    @Test
    void leLienEstRelatifSigneEtValable15Minutes() {
        Lien lien = a(T0, CLE).lien(export, Duration.ofMinutes(15)).block();

        assertThat(lien.url().isAbsolute()).isFalse();
        assertThat(lien.url().getPath()).isEqualTo("/api/public/comptes/exports/" + export + "/archive");
        assertThat(lien.expireLe()).isEqualTo(T0.plus(Duration.ofMinutes(15)));
        Matcher m = PARAMETRES.matcher(lien.url().toString());
        assertThat(m.find()).isTrue();
        assertThat(Long.parseLong(m.group(1))).isEqualTo(lien.expireLe().getEpochSecond());
        assertThat(m.group(2)).isEqualTo(a(T0, CLE).signer(export, lien.expireLe().getEpochSecond()));
    }

    @Test
    void uneSignatureFausseUnLienEchuOuUneAutreCleSontRefusesSansLireLaBase() {
        long echeance = T0.plus(Duration.ofMinutes(15)).getEpochSecond();
        String signature = a(T0, CLE).signer(export, echeance);

        StepVerifier.create(a(T0, CLE).ouvrir(export, echeance, signature + "x")).verifyComplete();
        StepVerifier.create(a(T0, CLE).ouvrir(UUID.randomUUID(), echeance, signature)).verifyComplete();
        StepVerifier.create(a(T0, CLE).ouvrir(export, echeance + 60, signature)).verifyComplete();
        StepVerifier.create(a(T0, CLE).ouvrir(export, echeance, null)).verifyComplete();
        StepVerifier.create(a(T0.plus(Duration.ofMinutes(16)), CLE).ouvrir(export, echeance, signature)).verifyComplete();
        StepVerifier.create(a(T0, "autre-cle".getBytes(StandardCharsets.UTF_8)).ouvrir(export, echeance, signature))
                .verifyComplete();
    }
}
