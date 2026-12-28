package com.yowyob.teachingeducation.comptes.application.service;

import com.yowyob.teachingeducation.comptes.domain.Consentement;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;

/**
 * Archive ZIP de l'export (CU02) : un fichier JSON lisible par section, et un LISEZMOI qui dit ce
 * que l'archive contient et ce qui est gardé par Yowyob.
 */
final class ArchiveExport {

    static final String LISEZMOI = "LISEZMOI.txt";
    private static final Pattern NOM_SECTION = Pattern.compile("[a-z0-9][a-z0-9-]{0,59}");
    private static final List<String> NOMS_RESERVES = List.of("compte", "consentements");

    private final ObjectWriter json;
    private final Duration conservation;

    ArchiveExport(ObjectMapper json, Duration conservation) {
        this.json = json.writerWithDefaultPrettyPrinter();
        this.conservation = conservation;
    }

    record Compte(String id, String email, String nomUtilisateur, Instant exporteLe) {
    }

    /** Les sections des autres modules suivent celles du module comptes, dans l'ordre reçu. */
    byte[] produire(Compte compte, List<Consentement> consentements, Map<String, Object> sections) {
        Map<String, Object> fichiers = new LinkedHashMap<>();
        fichiers.put("compte", compte);
        fichiers.put("consentements", consentements.stream().map(ConsentementExporte::de).toList());
        sections.forEach((nom, donnees) -> {
            if (!NOM_SECTION.matcher(nom).matches() || NOMS_RESERVES.contains(nom) || fichiers.containsKey(nom)) {
                throw new IllegalArgumentException("Nom de section d'export invalide ou en double : " + nom);
            }
            fichiers.put(nom, donnees);
        });
        ByteArrayOutputStream sortie = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(sortie, StandardCharsets.UTF_8)) {
            ecrire(zip, LISEZMOI, lisezMoi(compte, fichiers.keySet()).getBytes(StandardCharsets.UTF_8));
            for (Map.Entry<String, Object> f : fichiers.entrySet()) {
                ecrire(zip, f.getKey() + ".json", json.writeValueAsBytes(f.getValue()));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return sortie.toByteArray();
    }

    /** L'identifiant d'utilisateur est déjà dans compte.json : il n'est pas répété. */
    record ConsentementExporte(String document, String version, Instant accepteLe) {
        static ConsentementExporte de(Consentement c) {
            return new ConsentementExporte(c.document().name(), c.version(), c.accepteLe());
        }
    }

    private static String duree(Duration d) {
        long jours = d.toDays();
        if (jours >= 1 && d.equals(Duration.ofDays(jours))) {
            return jours == 1 ? "1 jour" : jours + " jours";
        }
        long heures = Math.max(1, d.toHours());
        return heures == 1 ? "1 heure" : heures + " heures";
    }

    private static void ecrire(ZipOutputStream zip, String nom, byte[] contenu) throws IOException {
        zip.putNextEntry(new ZipEntry(nom));
        zip.write(contenu);
        zip.closeEntry();
    }

    private String lisezMoi(Compte compte, Iterable<String> fichiers) {
        StringBuilder texte = new StringBuilder()
                .append("Export de vos données personnelles - Teaching/Education\n")
                .append("Compte : ").append(compte.id()).append('\n')
                .append("Produit le : ").append(compte.exporteLe()).append(" (UTC)\n\n")
                .append("Fichiers de cette archive (JSON) :\n");
        for (String f : fichiers) {
            texte.append("  - ").append(f).append(".json\n");
        }
        return texte.append('\n')
                .append("Votre identité (nom, e-mail, mot de passe, connexions) est gérée par Yowyob,\n")
                .append("qui fournit le compte : elle se consulte et s'exporte depuis votre compte Yowyob.\n")
                .append("Cette archive reste disponible ").append(duree(conservation))
                .append(", puis elle est supprimée.\n")
                .toString();
    }
}
