package com.yowyob.teachingeducation.catalogue.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Attribution d'un cours à un co-formateur (CU38, TE-08-16) : il édite et versionne le cours, sans
 * en décider la diffusion ni la soumission, et n'a accès ni aux revenus ni aux notes. Le retrait est
 * définitif (TE-15-11) ; une nouvelle attribution crée une nouvelle ligne.
 *
 * @param institutionId nul pour un cours public
 */
public record Attribution(UUID id, UUID coursId, UUID institutionId, String coFormateurId, String attribueePar,
        Instant attribueeLe, Instant retireeLe, String retireePar, String motifRetrait) {

    public static final int IDENTIFIANT_MAX = 64;

    public static Attribution nouvelle(Cours cours, String coFormateurId, String par, Instant maintenant) {
        String id = coFormateurId == null ? "" : coFormateurId.strip();
        if (id.isEmpty() || id.length() > IDENTIFIANT_MAX) {
            throw new ViolationRegle("CO_FORMATEUR_INVALIDE", "L'identifiant du co-formateur est invalide.");
        }
        if (cours.estDe(id)) {
            throw new ViolationRegle("CO_FORMATEUR_EST_AUTEUR", "L'auteur du cours ne peut pas en être co-formateur.");
        }
        return new Attribution(UUID.randomUUID(), cours.id(), cours.institutionId(), id, par, maintenant, null, null,
                null);
    }

    public boolean active() {
        return retireeLe == null;
    }

    public Attribution retirer(String par, String motif, Instant maintenant) {
        if (!active()) {
            throw new ViolationRegle("TRANSITION_INTERDITE", "Cette attribution est déjà retirée.");
        }
        String m = motif == null || motif.isBlank() ? null : motif.strip();
        return new Attribution(id, coursId, institutionId, coFormateurId, attribueePar, attribueeLe, maintenant, par, m);
    }
}
