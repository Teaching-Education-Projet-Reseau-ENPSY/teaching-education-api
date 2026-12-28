package com.yowyob.teachingeducation.plateforme.adapter.out.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("plateforme_notification")
record NotificationEntity(
        @Id UUID id,
        String destinataireId,
        UUID institutionId,
        String modele,
        String titre,
        String corps,
        String kernelDeliveryId,
        boolean inAppLivre,
        boolean emailLivre,
        boolean lue,
        Instant creeLe,
        String etat,
        int tentatives,
        Instant prochaineTentative,
        String erreur) {
}
