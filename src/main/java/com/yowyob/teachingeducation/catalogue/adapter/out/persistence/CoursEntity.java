package com.yowyob.teachingeducation.catalogue.adapter.out.persistence;

import com.yowyob.teachingeducation.shared.isolation.PorteeGlobale;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

/**
 * Ligne de {@code catalogue_cours}. {@code institutionId} est renseigné pour un cours privé campus
 * et NULL pour un cours public (contrainte de base : l'un si et seulement si l'autre).
 * {@code revision} : verrou optimiste, incrémenté à chaque mise à jour.
 */
@Table("catalogue_cours")
@PorteeGlobale(raison = "Un cours public n'a pas d'institution ; un cours PRIVE_CAMPUS en a une (contrainte "
        + "ck_catalogue_cours_institution) et le service contrôle ce périmètre avant tout accès.")
record CoursEntity(@Id UUID id, String auteurId, UUID institutionId, String diffusion, Instant creeLe,
        @Version Long revision) {
}
