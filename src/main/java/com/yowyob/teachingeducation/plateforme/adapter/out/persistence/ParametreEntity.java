package com.yowyob.teachingeducation.plateforme.adapter.out.persistence;

import com.yowyob.teachingeducation.shared.isolation.PorteeGlobale;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("plateforme_parametre_version")
@PorteeGlobale(raison = "Historique des paramètres globaux de la plateforme.")
record ParametreEntity(
        @Id UUID id,
        String cle,
        String valeur,
        Instant effetLe,
        String auteurId) {
}
