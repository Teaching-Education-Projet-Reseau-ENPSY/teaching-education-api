package com.yowyob.teachingeducation.catalogue.application.port.out;

import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Liens de prévisualisation, rangés par l'empreinte SHA-256 de leur jeton. */
public interface PrevisualisationsPort {

    Mono<Void> enregistrer(String empreinte, UUID coursId, int numero, String creePar, Instant creeLe, Instant expireLe);

    /** Vide si l'empreinte est inconnue ou si le lien a expiré à {@code maintenant}. */
    Mono<Lien> valide(String empreinte, Instant maintenant);

    record Lien(UUID coursId, int numero, Instant expireLe) {
    }
}
