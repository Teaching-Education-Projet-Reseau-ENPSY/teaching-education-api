package com.yowyob.teachingeducation.kernel;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * Sonde de la matrice des capacités du Kernel (docs/matrice-kernel.md) : appelle en LECTURE SEULE
 * (GET) un point d'API par capacité et consigne le statut HTTP dans
 * {@code target/sonde-kernel.md}. Aucun appel ne crée, modifie ni supprime de donnée.
 * {@code POST /api/realtime/tickets} (K26) n'y figure pas : l'isolation du canal d'une autre
 * organisation se vérifie en parcours, et dans {@code EnvoiNotificationsKernelTest} avec un Kernel simulé.
 *
 * <p>Ignorée par défaut, et donc en CI. Pour la lancer, avec ses propres variables (la clé n'est
 * jamais écrite dans le rapport ni dans les journaux) :
 *
 * <pre>
 * set -a; . ./.env; set +a
 * KERNEL_SONDE=true mvn -q test -Dtest=SondeCapacitesKernelTest
 * </pre>
 *
 * Lecture du statut : 2xx accessible ; 400/404 le point existe (paramètre ou objet manquant) ;
 * 401/403 il faut un jeton utilisateur ou un droit (à demander au titulaire du compte Yowyob) ;
 * 5xx ou délai dépassé : indisponible.
 */
@EnabledIfEnvironmentVariable(named = "KERNEL_SONDE", matches = "true")
class SondeCapacitesKernelTest {

    record Sonde(String capacite, String chemin) {
    }

    static final String INCONNU = UUID.randomUUID().toString();

    static final List<Sonde> SONDES = List.of(
            new Sonde("K01 AUTH configuration OpenID", "/.well-known/openid-configuration"),
            new Sonde("K02 AUTH clés publiques (JWKS)", "/.well-known/jwks.json"),
            new Sonde("K03 AUTH profil utilisateur (jeton requis)", "/api/users/me"),
            new Sonde("K06 ROLES rôles de la solution", "/api/roles"),
            new Sonde("K07 ROLES attributions", "/api/roles/assignments"),
            new Sonde("K08 ORGANIZATION recherche", "/api/organizations/search"),
            new Sonde("K09 ORGANIZATION lecture d'une organisation", "/api/organizations/" + INCONNU),
            new Sonde("K12 ORGANIZATION employés", "/api/employees"),
            new Sonde("K15 PLAN catalogue des plans", "/api/plans"),
            new Sonde("K16 PLAN souscriptions", "/api/plans/subscriptions"),
            new Sonde("K18 FILE métadonnées", "/api/files/" + INCONNU + "/metadata"),
            new Sonde("K19 FILE lien signé", "/api/files/" + INCONNU + "/signed-url"),
            new Sonde("K22 NOTIFICATION modèles", "/api/notifications/templates"),
            new Sonde("K23 NOTIFICATION fournisseurs (e-mail…)", "/api/notifications/providers"),
            new Sonde("K24 NOTIFICATION envois", "/api/notifications/deliveries"),
            new Sonde("K27 PAYMENT session de paiement", "/api/payments/checkout-sessions/" + INCONNU),
            new Sonde("K28 PAYMENT paiement invité", "/api/payments/guest-checkout/" + INCONNU),
            new Sonde("K30 PAYMENT portefeuilles visibles", "/api/payments/wallets/visible"),
            new Sonde("K32 PAYMENT séquestres", "/api/payments/escrows"),
            new Sonde("K34 ADMINISTRATION journal d'audit", "/api/administration/audit"),
            new Sonde("K35 ADMINISTRATION utilisateurs", "/api/administration/users"));

    @Test
    void sonderLesCapacitesEnLectureSeule() throws IOException, InterruptedException {
        String base = exiger("KERNEL_BASE_URL").replaceAll("/+$", "");
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

        List<String> lignes = new ArrayList<>();
        lignes.add("# Sonde du Kernel — " + Instant.now());
        lignes.add("");
        lignes.add("Base : `" + base + "` ; tenant : `" + System.getenv("KERNEL_TENANT_ID") + "` ; appel au nom de "
                + "l'application (sans jeton utilisateur).");
        lignes.add("");
        lignes.add("| Capacité | GET | Statut | Lecture |");
        lignes.add("|---|---|---|---|");
        for (Sonde sonde : SONDES) {
            String statut;
            try {
                HttpRequest requete = HttpRequest.newBuilder(URI.create(base + sonde.chemin()))
                        .timeout(Duration.ofSeconds(15))
                        .header("X-Client-Id", exiger("KERNEL_CLIENT_ID"))
                        .header("X-Api-Key", exiger("KERNEL_API_KEY"))
                        .header("X-Tenant-Id", exiger("KERNEL_TENANT_ID"))
                        .header("X-Correlation-Id", "sonde-" + UUID.randomUUID())
                        .GET().build();
                statut = String.valueOf(client.send(requete, HttpResponse.BodyHandlers.discarding()).statusCode());
            } catch (IOException e) {
                statut = "injoignable";
            }
            lignes.add("| " + sonde.capacite() + " | `" + sonde.chemin().replace(INCONNU, "{id}") + "` | " + statut
                    + " | " + lecture(statut) + " |");
        }
        Path rapport = Path.of("target", "sonde-kernel.md");
        Files.createDirectories(rapport.getParent());
        Files.writeString(rapport, String.join("\n", lignes) + "\n", StandardCharsets.UTF_8);
        System.out.println("Rapport écrit dans " + rapport.toAbsolutePath());
        assertThat(lignes).hasSize(SONDES.size() + 6);
    }

    private static String lecture(String statut) {
        return switch (statut.charAt(0)) {
            case '2' -> "accessible";
            case '4' -> switch (statut) {
                case "401", "403" -> "existe ; jeton utilisateur ou droit requis";
                case "404", "400", "405" -> "atteint (objet ou paramètre de test absent)";
                default -> "à examiner";
            };
            case '5' -> "erreur du Kernel";
            default -> "indisponible";
        };
    }

    private static String exiger(String variable) {
        String valeur = System.getenv(variable);
        if (valeur == null || valeur.isBlank()) {
            throw new IllegalStateException("Variable " + variable + " absente : chargez votre .env.");
        }
        return valeur;
    }
}
