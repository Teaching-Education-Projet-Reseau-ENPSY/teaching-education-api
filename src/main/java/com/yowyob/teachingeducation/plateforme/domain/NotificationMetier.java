package com.yowyob.teachingeducation.plateforme.domain;

import java.time.Instant;
import java.util.UUID;

/** Copie locale d'une notification (boîte in-app), liée éventuellement à une institution. */
public record NotificationMetier(UUID id, String destinataireId, UUID institutionId, ModeleNotification modele,
        String titre, String corps, String kernelDeliveryId, boolean lue, Instant creeLe) {

    public static final int TITRE_MAX = 180;
    public static final int CORPS_MAX = 4000;

    public NotificationMetier {
        if (id == null || destinataireId == null || destinataireId.isBlank() || modele == null || creeLe == null) {
            throw new IllegalArgumentException("Destinataire, modèle et date sont obligatoires.");
        }
        if (titre == null || titre.isBlank() || titre.length() > TITRE_MAX) {
            throw new IllegalArgumentException("Le titre est obligatoire et fait au plus " + TITRE_MAX + " caractères.");
        }
        if (corps == null || corps.length() > CORPS_MAX) {
            throw new IllegalArgumentException("Le corps fait au plus " + CORPS_MAX + " caractères.");
        }
    }

    public static NotificationMetier nouvelle(String destinataireId, UUID institutionId, ModeleNotification modele,
            String titre, String corps, String kernelDeliveryId) {
        return new NotificationMetier(UUID.randomUUID(), destinataireId, institutionId, modele, titre.trim(),
                corps == null ? "" : corps.trim(), kernelDeliveryId, false, Instant.now());
    }

    public NotificationMetier marquerLue() {
        return new NotificationMetier(id, destinataireId, institutionId, modele, titre, corps, kernelDeliveryId, true,
                creeLe);
    }

    public boolean estPour(String utilisateurId) {
        return destinataireId.equals(utilisateurId);
    }
}
