package com.yowyob.teachingeducation.institutions.adapter.out.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** Ligne de la table {@code institutions_invitation}. */
@Table("institutions_invitation")
record InvitationEntity(
        @Id UUID id,
        UUID institutionId,
        String email,
        String role,
        UUID programmeVersionId,
        String etat,
        Instant expireLe,
        String empreinteJeton,
        Instant creeLe,
        Instant modifieeLe,
        Instant accepteeLe,
        String accepteePar,
        Instant envoiLe,
        String kernelDeliveryId,
        String echecEnvoiRaison) {
}
