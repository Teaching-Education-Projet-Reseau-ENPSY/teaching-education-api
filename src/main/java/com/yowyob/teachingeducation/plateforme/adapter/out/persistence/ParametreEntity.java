package com.yowyob.teachingeducation.plateforme.adapter.out.persistence;

import com.yowyob.teachingeducation.shared.isolation.PorteeGlobale;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("plateforme_parametre")
@PorteeGlobale(raison = "Paramètres globaux de la plateforme.")
record ParametreEntity(
        @Id String cle,
        String valeur,
        Instant modifieLe) {
}
