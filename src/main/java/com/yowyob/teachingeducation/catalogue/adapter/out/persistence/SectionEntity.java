package com.yowyob.teachingeducation.catalogue.adapter.out.persistence;

import com.yowyob.teachingeducation.shared.isolation.PorteeGlobale;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** Ligne de {@code catalogue_section}. */
@Table("catalogue_section")
@PorteeGlobale(raison = "Rattachée à une version de cours ; voir VersionEntity.")
record SectionEntity(@Id UUID id, UUID versionId, String titre, int ordre) {
}
