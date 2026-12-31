package com.yowyob.teachingeducation.comptes.adapter.archives;

import com.yowyob.teachingeducation.comptes.ComptesProperties;
import com.yowyob.teachingeducation.comptes.application.port.in.ExporterDonneesUseCase.Lien;
import com.yowyob.teachingeducation.comptes.application.port.out.ArchivesExportPort;
import com.yowyob.teachingeducation.comptes.domain.Horodatage;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Base64;
import java.util.Set;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Archives gardées en base, liens signés par HMAC-SHA256 sur « identifiant.échéance ». Le lien ne
 * donne accès qu'à une archive d'un export encore PRET et non échu.
 */
@Component
public class ArchivesExportProvisoires implements ArchivesExportPort {

    static final String CHEMIN = "/api/public/comptes/exports/{exportId}/archive";
    private static final String ALGORITHME = "HmacSHA256";
    private static final Logger JOURNAL = LoggerFactory.getLogger(ArchivesExportProvisoires.class);
    /** Taille minimale du secret : celle d'une clé HMAC-SHA256. */
    static final int OCTETS_MIN = 32;
    /** Profils où une clé aléatoire est tolérée (liens perdus au redémarrage). */
    static final Set<String> PROFILS_TOLERANTS = Set.of("local", "dev", "test");

    private final DatabaseClient base;
    private final byte[] cle;
    private final Clock horloge;

    @Autowired
    public ArchivesExportProvisoires(DatabaseClient base, ComptesProperties proprietes, Environment environnement) {
        this(base, cle(proprietes.exports().secret(), environnement.getActiveProfiles()), Clock.systemUTC());
    }

    ArchivesExportProvisoires(DatabaseClient base, byte[] cle, Clock horloge) {
        this.base = base;
        this.cle = cle.clone();
        this.horloge = horloge;
    }

    @Override
    public Mono<Void> ranger(UUID exportId, String utilisateurId, byte[] contenu) {
        return base.sql("""
                INSERT INTO comptes_export_archive (export_id, utilisateur_id, contenu, rangee_le)
                VALUES (:id, :utilisateur, :contenu, :le)
                ON CONFLICT (export_id) DO UPDATE SET contenu = EXCLUDED.contenu, rangee_le = EXCLUDED.rangee_le""")
                .bind("id", exportId)
                .bind("utilisateur", utilisateurId)
                .bind("contenu", contenu)
                .bind("le", Horodatage.maintenant())
                .then();
    }

    @Override
    public Mono<Lien> lien(UUID exportId, Duration duree) {
        Instant expire = horloge.instant().plus(duree).truncatedTo(ChronoUnit.SECONDS);
        long echeance = expire.getEpochSecond();
        URI url = URI.create(CHEMIN.replace("{exportId}", exportId.toString())
                + "?expire=" + echeance + "&signature=" + signer(exportId, echeance));
        return Mono.just(new Lien(url, expire));
    }

    @Override
    public Mono<Void> supprimer(UUID exportId) {
        return base.sql("DELETE FROM comptes_export_archive WHERE export_id = :id").bind("id", exportId).then();
    }

    /** Vide si la signature est fausse, le lien échu, ou l'export n'est plus PRET ou est échu. */
    public Mono<byte[]> ouvrir(UUID exportId, long echeance, String signature) {
        if (signature == null || echeance <= horloge.instant().getEpochSecond()
                || !MessageDigest.isEqual(signer(exportId, echeance).getBytes(StandardCharsets.US_ASCII),
                        signature.getBytes(StandardCharsets.US_ASCII))) {
            return Mono.empty();
        }
        return base.sql("""
                SELECT a.contenu FROM comptes_export_archive a
                JOIN comptes_export e ON e.id = a.export_id
                WHERE a.export_id = :id AND e.etat = 'PRET' AND e.disponible_jusqu_au > :maintenant""")
                .bind("id", exportId)
                .bind("maintenant", horloge.instant())
                .map(ligne -> ligne.get("contenu", byte[].class))
                .one();
    }

    String signer(UUID exportId, long echeance) {
        try {
            Mac mac = Mac.getInstance(ALGORITHME);
            mac.init(new SecretKeySpec(cle, ALGORITHME));
            byte[] empreinte = mac.doFinal((exportId + "." + echeance).getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(empreinte);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Signature des liens d'export impossible.", e);
        }
    }

    /**
     * Secret fixé : 32 octets au moins, quel que soit le profil. Vide : refusé, sauf dans les profils
     * local, dev et test où une clé aléatoire est tirée. Sans cela, les liens deviendraient invalides
     * après un redémarrage ou sur une autre instance. Le message ne montre jamais le secret.
     */
    static byte[] cle(String secret, String... profils) {
        if (secret != null && !secret.isBlank()) {
            byte[] octets = secret.getBytes(StandardCharsets.UTF_8);
            if (octets.length < OCTETS_MIN) {
                throw new IllegalStateException("TEACHING_COMPTES_EXPORTS_SECRET trop court (" + octets.length
                        + " octets) : il en faut " + OCTETS_MIN + " au moins, par exemple `openssl rand -base64 48`.");
            }
            return octets;
        }
        if (Arrays.stream(profils).noneMatch(PROFILS_TOLERANTS::contains)) {
            throw new IllegalStateException("TEACHING_COMPTES_EXPORTS_SECRET est obligatoire hors des profils "
                    + PROFILS_TOLERANTS + " (profils actifs : " + Arrays.toString(profils) + ") : sans lui, les liens "
                    + "d'export deviennent invalides après un redémarrage ou sur une autre instance.");
        }
        JOURNAL.warn("TEACHING_COMPTES_EXPORTS_SECRET vide (profil de développement) : clé aléatoire, les liens "
                + "d'export ne valent que pour cette instance et jusqu'à son redémarrage.");
        byte[] aleatoire = new byte[32];
        new SecureRandom().nextBytes(aleatoire);
        return aleatoire;
    }
}
