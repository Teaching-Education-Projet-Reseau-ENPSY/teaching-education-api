package com.yowyob.teachingeducation.plateforme.adapter.out.persistence;

import com.yowyob.teachingeducation.shared.isolation.PorteeGlobale;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("plateforme_journal")
@PorteeGlobale(raison = "Journal des actions d'administration de la plateforme, hors institution.")
record JournalEntity(
        @Id UUID id,
        String acteurId,
        String action,
        String cibleId,
        String detail,
        String adresseIp,
        Instant creeLe) {
}
