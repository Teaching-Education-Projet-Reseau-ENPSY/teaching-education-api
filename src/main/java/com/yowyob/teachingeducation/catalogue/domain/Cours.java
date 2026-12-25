package com.yowyob.teachingeducation.catalogue.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Identité d'un cours : qui l'a créé, où il est diffusé. Le contenu (titre, sections, unités) est
 * dans ses {@link VersionCours}.
 *
 * <p>Un cours PRIVE_CAMPUS appartient à une institution ; un cours public n'en a pas. Cette règle
 * est le rempart de l'isolation (RNF-06, TE-08-12) : elle est vérifiée ici ET par une contrainte
 * de la base.
 *
 * @param auteurId      identifiant Kernel de l'auteur (claim {@code sub})
 * @param institutionId renseigné si et seulement si le cours est PRIVE_CAMPUS
 * @param revision      révision lue en base (verrou optimiste) ; 0 pour un cours pas encore enregistré
 */
public record Cours(UUID id, String auteurId, UUID institutionId, ModeDiffusion diffusion, Instant creeLe,
        long revision) {

    public Cours {
        if (id == null || auteurId == null || auteurId.isBlank() || diffusion == null || creeLe == null) {
            throw new IllegalArgumentException("Identifiant, auteur, diffusion et date sont obligatoires.");
        }
        if ((diffusion == ModeDiffusion.PRIVE_CAMPUS) != (institutionId != null)) {
            throw new IllegalArgumentException(
                    "Un cours privé campus appartient à une institution ; un cours public n'en a pas.");
        }
    }

    /** Cours pas encore enregistré (révision 0). */
    public Cours(UUID id, String auteurId, UUID institutionId, ModeDiffusion diffusion, Instant creeLe) {
        this(id, auteurId, institutionId, diffusion, creeLe, 0L);
    }

    public static Cours nouveau(String auteurId, UUID institutionId, ModeDiffusion diffusion) {
        return new Cours(UUID.randomUUID(), auteurId, institutionId, diffusion, Instant.now());
    }

    public boolean estDuCampus() {
        return institutionId != null;
    }

    public boolean estDe(String utilisateurId) {
        return auteurId.equals(utilisateurId);
    }

    /**
     * Bascule entre gratuit et payant. Un cours privé ne devient jamais public (et inversement) :
     * un contenu public issu d'un cours de campus est un AUTRE cours, soumis à modération
     * (TE-08-51).
     */
    public Cours changerDiffusion(ModeDiffusion cible) {
        if (cible == diffusion) {
            return this;
        }
        if (!diffusion.estPublic() || !cible.estPublic()) {
            throw new ViolationRegle("DIFFUSION_NON_MODIFIABLE",
                    "Un cours privé campus ne devient pas public, et inversement : créez un cours distinct.");
        }
        return new Cours(id, auteurId, institutionId, cible, creeLe, revision);
    }
}
