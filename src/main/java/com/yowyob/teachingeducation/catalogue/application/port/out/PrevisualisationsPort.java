package com.yowyob.teachingeducation.catalogue.application.port.out;

import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Liens de prévisualisation, rangés par l'empreinte SHA-256 de leur jeton. */
public interface PrevisualisationsPort {

    Mono<Void> enregistrer(UUID id, String empreinte, UUID coursId, int numero, String creePar, Instant creeLe,
            Instant expireLe);

    /** Vide si l'empreinte est inconnue (ou révoquée) ou si le lien a expiré à {@code maintenant}. */
    Mono<Lien> valide(String empreinte, Instant maintenant);

    /** Liens non expirés du cours, les plus récents d'abord. */
    Flux<LienActif> actifs(UUID coursId, Instant maintenant);

    /** Supprime le lien du cours ; faux s'il n'existe pas. */
    Mono<Boolean> supprimer(UUID id, UUID coursId);

    /** Supprime les liens expirés à {@code maintenant} ; renvoie leur nombre. */
    Mono<Long> purgerExpires(Instant maintenant);

    record Lien(UUID coursId, int numero, Instant expireLe) {
    }

    record LienActif(UUID id, int numero, String creePar, Instant creeLe, Instant expireLe) {
    }
}
