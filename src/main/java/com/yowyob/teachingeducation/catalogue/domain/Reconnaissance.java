package com.yowyob.teachingeducation.catalogue.domain;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/**
 * Demande de reconnaissance d'un cours public (CU49, CU50, RF-PAR-01) : justificatifs déposés par
 * l'auteur, acceptés ou refusés avec motif par l'administrateur de la plateforme. Le badge
 * « reconnue » d'un cours découle de sa dernière demande ACCEPTEE.
 *
 * @param justificatifs fichiers M9 (usage JUSTIFICATIF) de l'auteur, dans l'ordre du dépôt
 */
public record Reconnaissance(UUID id, UUID coursId, String auteurId, Etat etat, String motif, Instant deposeeLe,
        Instant decideeLe, String decideurId, List<UUID> justificatifs, long revision) {

    public static final int JUSTIFICATIFS_MAX = 10;
    public static final int MOTIF_MAX = 1000;

    public enum Etat {
        EN_ATTENTE, ACCEPTEE, REFUSEE
    }

    public Reconnaissance {
        if (id == null || coursId == null || auteurId == null || etat == null || deposeeLe == null) {
            throw new IllegalArgumentException("Champs obligatoires de la demande manquants.");
        }
        justificatifs = justificatifs == null ? List.of() : List.copyOf(justificatifs);
    }

    public static Reconnaissance deposer(UUID coursId, String auteurId, List<UUID> justificatifs, Instant maintenant) {
        if (justificatifs == null || justificatifs.isEmpty() || justificatifs.size() > JUSTIFICATIFS_MAX) {
            throw new ViolationRegle("JUSTIFICATIFS_INVALIDES",
                    "Déposez de 1 à " + JUSTIFICATIFS_MAX + " justificatifs.");
        }
        if (justificatifs.stream().anyMatch(java.util.Objects::isNull)
                || new HashSet<>(justificatifs).size() != justificatifs.size()) {
            throw new ViolationRegle("JUSTIFICATIFS_INVALIDES", "Chaque justificatif est un fichier distinct.");
        }
        return new Reconnaissance(UUID.randomUUID(), coursId, auteurId, Etat.EN_ATTENTE, null,
                maintenant.truncatedTo(java.time.temporal.ChronoUnit.MICROS), null, null, justificatifs, 0L);
    }

    public Reconnaissance accepter(String par, Instant maintenant) {
        exigerEnAttente();
        return decider(Etat.ACCEPTEE, null, par, maintenant);
    }

    public Reconnaissance refuser(String motifRefus, String par, Instant maintenant) {
        exigerEnAttente();
        if (motifRefus == null || motifRefus.isBlank()) {
            throw new ViolationRegle("MOTIF_OBLIGATOIRE", "Un refus porte un motif.");
        }
        if (motifRefus.strip().length() > MOTIF_MAX) {
            throw new ViolationRegle("MOTIF_OBLIGATOIRE", "Le motif fait au plus " + MOTIF_MAX + " caractères.");
        }
        return decider(Etat.REFUSEE, motifRefus.strip(), par, maintenant);
    }

    private void exigerEnAttente() {
        if (etat != Etat.EN_ATTENTE) {
            throw new ViolationRegle("TRANSITION_INTERDITE", "Cette demande a déjà été décidée.");
        }
    }

    private Reconnaissance decider(Etat nouvelEtat, String motifDecision, String par, Instant maintenant) {
        return new Reconnaissance(id, coursId, auteurId, nouvelEtat, motifDecision, deposeeLe, maintenant, par,
                justificatifs, revision);
    }
}
