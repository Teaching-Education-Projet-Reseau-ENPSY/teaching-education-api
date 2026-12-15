package com.yowyob.teachingeducation.catalogue.adapter.out.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/**
 * Ligne de {@code catalogue_cours}. {@code institutionId} est renseigné pour un cours privé campus
 * et NULL pour un cours public (contrainte de base : l'un si et seulement si l'autre).
 */
@Table("catalogue_cours")
record CoursEntity(@Id UUID id, String auteurId, UUID institutionId, String diffusion, Instant creeLe) {
}
