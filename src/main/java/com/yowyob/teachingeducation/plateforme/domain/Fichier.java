package com.yowyob.teachingeducation.plateforme.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Métadonnée locale d'un fichier stocké par le core FILE. L'octet n'est pas ici : on garde
 * l'identifiant Kernel, le propriétaire et l'institution (null = fichier public / catalogue).
 */
public record Fichier(UUID id, String kernelFileId, UUID institutionId, String proprietaireId, UsageFichier usage,
        String nom, String typeMime, long tailleOctets, Instant creeLe) {

    public static final int NOM_MAX = 255;
    public static final int KERNEL_ID_MAX = 128;

    public Fichier {
        if (id == null || kernelFileId == null || kernelFileId.isBlank() || proprietaireId == null
                || proprietaireId.isBlank() || usage == null || creeLe == null) {
            throw new IllegalArgumentException("Identifiant Kernel, propriétaire, usage et date sont obligatoires.");
        }
        if (kernelFileId.length() > KERNEL_ID_MAX) {
            throw new IllegalArgumentException("Identifiant Kernel trop long.");
        }
        if (nom == null || nom.isBlank() || nom.length() > NOM_MAX) {
            throw new IllegalArgumentException("Le nom est obligatoire et fait au plus " + NOM_MAX + " caractères.");
        }
        usage.verifier(typeMime, tailleOctets);
        if (proprietaireId.length() > 64) {
            throw new IllegalArgumentException("Identifiant propriétaire trop long.");
        }
    }

    public static Fichier nouveau(String kernelFileId, UUID institutionId, String proprietaireId, UsageFichier usage,
            String nom, String typeMime, long tailleOctets) {
        return new Fichier(UUID.randomUUID(), kernelFileId.trim(), institutionId, proprietaireId, usage, nom.trim(),
                typeMime.trim().toLowerCase(), tailleOctets, Instant.now());
    }

    public boolean estPublic() {
        return institutionId == null;
    }

    public boolean appartientA(UUID institution) {
        return institutionId != null && institutionId.equals(institution);
    }

    public boolean estProprietaire(String utilisateurId) {
        return proprietaireId.equals(utilisateurId);
    }

    public Fichier rattacherA(UUID institution) {
        if (institution == null) {
            throw new IllegalArgumentException("L'institution de rattachement est obligatoire.");
        }
        return new Fichier(id, kernelFileId, institution, proprietaireId, usage, nom, typeMime, tailleOctets, creeLe);
    }
}
