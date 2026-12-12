package com.yowyob.teachingeducation.catalogue.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Ligne d'une liste (catalogue public, file de modération) : un cours et UNE de ses versions, sans
 * sections ni contenus.
 */
public record ResumeCours(UUID coursId, String auteurId, UUID institutionId, ModeDiffusion diffusion, int numero,
        EtatVersion etat, String titre, String description, String langue, Instant creeLe, Instant publieeLe) {
}
