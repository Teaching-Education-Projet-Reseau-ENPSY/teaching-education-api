package com.yowyob.teachingeducation.catalogue.application.service;

import static com.yowyob.teachingeducation.catalogue.application.service.Traductions.traduire;

import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CoursDetail;
import com.yowyob.teachingeducation.catalogue.application.port.in.LireContenusUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.in.PrevisualiserCoursUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.out.AttributionsRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.CoursRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.PrevisualisationsPort;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Prévisualisation (voir {@link PrevisualiserCoursUseCase}). Sans transaction à la consultation : les
 * liens de lecture sont signés par le Kernel.
 */
@Service
public class PrevisualisationService implements PrevisualiserCoursUseCase {

    private static final SecureRandom ALEA = new SecureRandom();

    private final CoursRepositoryPort depot;
    private final PrevisualisationsPort liens;
    private final LireContenusUseCase contenus;
    private final HabilitationCours habilitation;

    public PrevisualisationService(ContexteRequete contexte, CoursRepositoryPort depot,
            AttributionsRepositoryPort attributions, PrevisualisationsPort liens, LireContenusUseCase contenus) {
        this.depot = depot;
        this.liens = liens;
        this.contenus = contenus;
        this.habilitation = new HabilitationCours(contexte, depot, attributions);
    }

    @Override
    public Mono<Previsualisation> creer(UUID coursId) {
        return traduire(habilitation.acteur(coursId).flatMap(a -> depot.derniereVersion(coursId).flatMap(v -> {
            String jeton = jeton();
            Instant maintenant = Instant.now();
            Instant expire = maintenant.plus(Duration.ofDays(DUREE_JOURS));
            return liens.enregistrer(empreinte(jeton), coursId, v.numero(), a.acteurId(), maintenant, expire)
                    .thenReturn(new Previsualisation(jeton, coursId, v.numero(), expire));
        })));
    }

    @Override
    public Mono<Rendu> consulter(String jeton) {
        if (jeton == null || jeton.isBlank() || jeton.length() > 64) {
            return Mono.error(introuvable());
        }
        return liens.valide(empreinte(jeton), Instant.now())
                .flatMap(l -> depot.trouverCours(l.coursId()).flatMap(cours -> depot.version(l.coursId(), l.numero())
                        .map(v -> new CoursDetail(cours, v)))
                        .flatMap(detail -> contenus.liensDeLecture(detail).map(m -> new Rendu(detail, m, l.expireLe()))))
                .switchIfEmpty(Mono.error(PrevisualisationService::introuvable));
    }

    private static Erreurs.RessourceIntrouvable introuvable() {
        return new Erreurs.RessourceIntrouvable("Prévisualisation introuvable ou expirée.");
    }

    private static String jeton() {
        byte[] octets = new byte[32];
        ALEA.nextBytes(octets);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
    }

    static String empreinte(String jeton) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(jeton.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
