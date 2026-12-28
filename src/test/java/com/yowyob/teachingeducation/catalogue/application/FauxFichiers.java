package com.yowyob.teachingeducation.catalogue.application;

import com.yowyob.teachingeducation.catalogue.application.port.out.FichiersPort;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Fichiers rattachés en mémoire : propriétaire et institution ({@code null} = public). Un fichier
 * public a un lien de lecture ; un fichier de campus n'en a pas.
 */
final class FauxFichiers implements FichiersPort {

    private record Fichier(String proprietaire, UUID institution, boolean justificatif) {

        Fichier(String proprietaire, UUID institution) {
            this(proprietaire, institution, false);
        }
    }

    private final Map<UUID, Fichier> fichiers = new HashMap<>();

    /** Rattache un fichier public appartenant à {@code proprietaire}. */
    UUID public_(String proprietaire) {
        UUID id = UUID.randomUUID();
        fichiers.put(id, new Fichier(proprietaire, null));
        return id;
    }

    /** Rattache un fichier de l'institution donnée, appartenant à {@code proprietaire}. */
    UUID campus(String proprietaire, UUID institution) {
        UUID id = UUID.randomUUID();
        fichiers.put(id, new Fichier(proprietaire, institution));
        return id;
    }

    @Override
    public Mono<Void> verifierDepot(UUID fichierId, String deposantId, UUID institutionId) {
        Fichier f = fichiers.get(fichierId);
        if (f == null || !java.util.Objects.equals(f.institution(), institutionId)) {
            return Mono.error(new FichierRefuse("Fichier introuvable."));
        }
        if (!f.proprietaire().equals(deposantId)) {
            return Mono.error(new FichierRefuse("Ce fichier ne vous appartient pas."));
        }
        return Mono.empty();
    }

    /** Rattache un justificatif hors campus appartenant à {@code proprietaire}. */
    UUID justificatif(String proprietaire) {
        UUID id = UUID.randomUUID();
        fichiers.put(id, new Fichier(proprietaire, null, true));
        return id;
    }

    @Override
    public Mono<Void> verifierJustificatif(UUID fichierId, String deposantId) {
        Fichier f = fichiers.get(fichierId);
        if (f == null || f.institution() != null || !f.justificatif()) {
            return Mono.error(new FichierRefuse("Justificatif introuvable."));
        }
        if (!f.proprietaire().equals(deposantId)) {
            return Mono.error(new FichierRefuse("Ce justificatif ne vous appartient pas."));
        }
        return Mono.empty();
    }

    @Override
    public Mono<String> lien(UUID fichierId, UUID institutionId) {
        Fichier f = fichiers.get(fichierId);
        return f == null || !java.util.Objects.equals(f.institution(), institutionId) ? Mono.empty()
                : Mono.just("https://fichiers.test/" + fichierId);
    }

    @Override
    public Mono<String> lienPublic(UUID fichierId) {
        Fichier f = fichiers.get(fichierId);
        return f == null || f.institution() != null ? Mono.empty() : Mono.just("https://fichiers.test/" + fichierId);
    }
}
