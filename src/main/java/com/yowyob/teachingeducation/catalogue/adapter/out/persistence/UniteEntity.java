package com.yowyob.teachingeducation.catalogue.adapter.out.persistence;

import com.yowyob.teachingeducation.shared.isolation.PorteeGlobale;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/**
 * Ligne de {@code catalogue_unite}. {@code ligneId} identifie la ligne (une par version) ;
 * {@code uniteId} est l'identifiant STABLE de l'unité, repris à l'identique dans chaque version.
 */
@Table("catalogue_unite")
@PorteeGlobale(raison = "Rattachée à une version de cours ; voir VersionEntity.")
record UniteEntity(@Id UUID ligneId, UUID uniteId, UUID versionId, UUID sectionId, String titre, int ordre,
        String type, boolean obligatoire, boolean telechargeable, boolean apercu, Integer nombreElements,
        String fichierId, String texte, String url) {
}
