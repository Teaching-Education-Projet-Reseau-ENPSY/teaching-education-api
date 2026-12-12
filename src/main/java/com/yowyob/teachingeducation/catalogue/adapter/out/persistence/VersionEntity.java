package com.yowyob.teachingeducation.catalogue.adapter.out.persistence;

import com.yowyob.teachingeducation.shared.isolation.PorteeGlobale;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

/** Ligne de {@code catalogue_cours_version} ; {@code revision} : verrou optimiste. */
@Table("catalogue_cours_version")
@PorteeGlobale(raison = "Rattachée à un cours ; l'institution éventuelle est portée par catalogue_cours et le service "
        + "contrôle le cours avant tout accès à ses versions.")
record VersionEntity(@Id UUID id, UUID coursId, int numero, String etat, String titre, String description,
        String langue, String motifDecision, Instant creeLe, Instant publieeLe, String categorie, String niveau,
        Instant soumiseLe, @Version Long revision) {
}
