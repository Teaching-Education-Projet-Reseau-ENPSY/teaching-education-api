package com.yowyob.teachingeducation.catalogue.application.service;

import static com.yowyob.teachingeducation.catalogue.application.service.Traductions.traduire;

import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CoursDetail;
import com.yowyob.teachingeducation.catalogue.application.port.in.LireContenusUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.in.PrevisualiserCoursUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.out.AttributionsRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.CoursRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.JournalPort;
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
import reactor.core.publisher.Flux;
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
    private final JournalPort journal;

    public PrevisualisationService(ContexteRequete contexte, CoursRepositoryPort depot,
            AttributionsRepositoryPort attributions, PrevisualisationsPort liens, LireContenusUseCase contenus,
            JournalPort journal) {
        this.journal = journal;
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
            UUID id = UUID.randomUUID();
            // les liens expirés ne servent plus : ils sont supprimés à chaque création
            return liens.purgerExpires(maintenant)
                    .then(liens.enregistrer(id, empreinte(jeton), coursId, v.numero(), a.acteurId(), maintenant, expire))
                    .thenReturn(new Previsualisation(id, jeton, coursId, v.numero(), expire));
        })));
    }

    @Override
    public Flux<LienPrevisualisation> liens(UUID coursId) {
        return traduire(habilitation.acteur(coursId)).flatMapMany(a -> liens.actifs(coursId, Instant.now())
                .map(l -> new LienPrevisualisation(l.id(), l.numero(), l.creePar(), l.creeLe(), l.expireLe())));
    }

    @Override
    public Mono<Void> revoquer(UUID coursId, UUID lienId) {
        return traduire(habilitation.acteur(coursId).flatMap(a -> liens.actifs(coursId, Instant.now())
                .filter(l -> l.id().equals(lienId)).next()
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Lien de prévisualisation introuvable.")))
                .flatMap(l -> liens.supprimer(lienId, coursId))
                .then(journal.journaliser(a.acteurId(), "PREVISUALISATION_REVOQUEE", coursId, lienId.toString()))));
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
