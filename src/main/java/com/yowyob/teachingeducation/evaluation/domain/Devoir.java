package com.yowyob.teachingeducation.evaluation.domain;

import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Devoir donné par un formateur sur une matière (RF-EVA-01, CU19).
 */
public record Devoir(
        UUID id,
        UUID institutionId,
        UUID matiereId,
        String titre,
        String consignes,
        Instant dateLimite,
        Long tailleMaxOctets,
        String typesAutorises,
        StatutDevoir statut,
        int version,
        String createurId,
        Instant creeLe,
        Instant modifieLe,
        Instant publieLe,
        Instant fermeLe) {

    public static final int TITRE_MAX = 150;
    public static final int CONSIGNES_MAX = 5000;

    public Devoir {
        if (id == null || institutionId == null || matiereId == null || createurId == null
                || creeLe == null || modifieLe == null || dateLimite == null || statut == null) {
            throw new IllegalArgumentException("Les champs obligatoires du devoir doivent être renseignés.");
        }
        if (titre == null || titre.isBlank() || titre.length() > TITRE_MAX) {
            throw new IllegalArgumentException("Le titre du devoir est obligatoire (max " + TITRE_MAX + " caractères).");
        }
        if (consignes == null || consignes.isBlank() || consignes.length() > CONSIGNES_MAX) {
            throw new IllegalArgumentException("Les consignes sont obligatoires (max " + CONSIGNES_MAX + " caractères).");
        }
        if (tailleMaxOctets != null && tailleMaxOctets <= 0) {
            throw new IllegalArgumentException("La taille maximale de fichier doit être positive.");
        }
        if (version < 1) {
            throw new IllegalArgumentException("La version du devoir doit être positive.");
        }
    }

    public static Devoir nouveau(UUID institutionId, UUID matiereId, String titre, String consignes,
            Instant dateLimite, Long tailleMaxOctets, String typesAutorises, String createurId) {
        Instant maintenant = Instant.now();
        return new Devoir(UUID.randomUUID(), institutionId, matiereId,
                titre == null ? null : titre.trim(),
                consignes == null ? null : consignes.trim(),
                dateLimite, tailleMaxOctets, normaliserTypes(typesAutorises),
                StatutDevoir.BROUILLON, 1, createurId, maintenant, maintenant, null, null);
    }

    public Devoir publier(Instant maintenant) {
        if (statut == StatutDevoir.FERME) {
            throw new EvaluationRegleException("DEVOIR_FERME", "Un devoir fermé ne peut plus être publié.");
        }
        if (statut == StatutDevoir.PUBLIE) {
            return this;
        }
        return new Devoir(id, institutionId, matiereId, titre, consignes, dateLimite, tailleMaxOctets,
                typesAutorises, StatutDevoir.PUBLIE, version, createurId, creeLe, maintenant, maintenant, null);
    }

    public Devoir fermer(Instant maintenant) {
        if (statut == StatutDevoir.FERME) {
            return this;
        }
        return new Devoir(id, institutionId, matiereId, titre, consignes, dateLimite, tailleMaxOctets,
                typesAutorises, StatutDevoir.FERME, version, createurId, creeLe, maintenant, publieLe, maintenant);
    }

    /**
     * Modifie le devoir. Si le devoir est déjà publié, incrémente la version (CU19 2a) afin que
     * l'ancienne version soit archivée par le service.
     */
    public Devoir modifier(String nouveauTitre, String nouvellesConsignes, Instant nouvelleDateLimite,
            Long nouvelleTailleMax, String nouveauxTypes, Instant maintenant) {
        if (statut == StatutDevoir.FERME) {
            throw new EvaluationRegleException("DEVOIR_FERME", "Un devoir fermé ne peut plus être modifié.");
        }
        int nouvelleVersion = statut == StatutDevoir.PUBLIE ? version + 1 : version;
        return new Devoir(id, institutionId, matiereId,
                nouveauTitre == null ? null : nouveauTitre.trim(),
                nouvellesConsignes == null ? null : nouvellesConsignes.trim(),
                nouvelleDateLimite, nouvelleTailleMax, normaliserTypes(nouveauxTypes),
                statut, nouvelleVersion, createurId, creeLe, maintenant, publieLe, fermeLe);
    }

    public boolean estVisibleAuxEtudiants() {
        return statut == StatutDevoir.PUBLIE || statut == StatutDevoir.FERME;
    }

    public void verifierDepotAutorise(String typeFichier, Long tailleOctets) {
        if (statut == StatutDevoir.BROUILLON) {
            throw new EvaluationRegleException("DEVOIR_NON_PUBLIE", "Ce devoir n'est pas encore publié.");
        }
        if (statut == StatutDevoir.FERME) {
            throw new EvaluationRegleException("DEVOIR_FERME", "Ce devoir est fermé : aucun dépôt n'est plus accepté.");
        }
        if (tailleMaxOctets != null && tailleOctets != null && tailleOctets > tailleMaxOctets) {
            throw new EvaluationRegleException("TAILLE_FICHIER_DEPASSEE",
                    "La taille du fichier dépasse le maximum autorisé (" + tailleMaxOctets + " octets).");
        }
        if (typesAutorises != null && !typesAutorises.isBlank() && typeFichier != null && !typeFichier.isBlank()) {
            Set<String> autorises = Arrays.stream(typesAutorises.split(","))
                    .map(String::trim)
                    .map(s -> s.toLowerCase(Locale.ROOT))
                    .filter(s -> !s.isBlank())
                    .collect(Collectors.toSet());
            String typeNormalise = typeFichier.trim().toLowerCase(Locale.ROOT);
            if (!autorises.isEmpty() && !autorises.contains(typeNormalise)) {
                throw new EvaluationRegleException("FICHIER_NON_AUTORISE",
                        "Type de fichier non autorisé. Formats acceptés : " + typesAutorises + ".");
            }
        }
    }

    private static String normaliserTypes(String typesAutorises) {
        if (typesAutorises == null || typesAutorises.isBlank()) {
            return null;
        }
        return Arrays.stream(typesAutorises.split(","))
                .map(String::trim)
                .map(s -> s.toLowerCase(Locale.ROOT))
                .filter(s -> !s.isBlank())
                .collect(Collectors.joining(","));
    }

    public enum StatutDevoir {
        BROUILLON,
        PUBLIE,
        FERME
    }

    public record VersionDevoir(
            UUID id,
            UUID institutionId,
            UUID devoirId,
            int version,
            String titre,
            String consignes,
            Instant dateLimite,
            String modifiePar,
            Instant modifieLe) {

        public static VersionDevoir depuis(Devoir devoir, String modifiePar, Instant maintenant) {
            return new VersionDevoir(UUID.randomUUID(), devoir.institutionId(), devoir.id(),
                    devoir.version(), devoir.titre(), devoir.consignes(), devoir.dateLimite(), modifiePar, maintenant);
        }
    }
}
