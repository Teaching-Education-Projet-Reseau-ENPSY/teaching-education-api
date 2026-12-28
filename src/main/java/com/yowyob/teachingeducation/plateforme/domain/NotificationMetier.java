package com.yowyob.teachingeducation.plateforme.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

public record NotificationMetier(UUID id, String destinataireId, UUID institutionId, ModeleNotification modele,
        String titre, String corps, String kernelDeliveryId, boolean inAppLivre, boolean emailLivre, boolean lue,
        Instant creeLe, EtatEnvoi etat, int tentatives, Instant prochaineTentative, String erreur) {

    public static final int TITRE_MAX = 180;
    public static final int CORPS_MAX = 4000;
    public static final int TENTATIVES_MAX = 5;

    public NotificationMetier {
        if (id == null || destinataireId == null || destinataireId.isBlank() || modele == null || creeLe == null
                || etat == null) {
            throw new IllegalArgumentException("Destinataire, modèle, état et date sont obligatoires.");
        }
        if (titre == null || titre.isBlank() || titre.length() > TITRE_MAX) {
            throw new IllegalArgumentException("Le titre est obligatoire et fait au plus " + TITRE_MAX + " caractères.");
        }
        if (corps == null || corps.length() > CORPS_MAX) {
            throw new IllegalArgumentException("Le corps fait au plus " + CORPS_MAX + " caractères.");
        }
    }

    public static NotificationMetier nouvelle(String destinataireId, UUID institutionId, ModeleNotification modele,
            String titre, String corps) {
        Instant maintenant = Instant.now();
        return new NotificationMetier(UUID.randomUUID(), destinataireId, institutionId, modele, titre.trim(),
                corps == null ? "" : corps.trim(), null, false, false, false, maintenant, EtatEnvoi.EN_ATTENTE, 0,
                maintenant.plus(Duration.ofMinutes(1)), null);
    }

    public NotificationMetier marquerLue() {
        return new NotificationMetier(id, destinataireId, institutionId, modele, titre, corps, kernelDeliveryId,
                inAppLivre, emailLivre, true, creeLe, etat, tentatives, prochaineTentative, erreur);
    }

    public NotificationMetier canalLivre(CanalNotification canal, String deliveryId) {
        boolean inApp = inAppLivre || canal == CanalNotification.IN_APP;
        boolean email = emailLivre || canal == CanalNotification.EMAIL;
        String idLivraison = kernelDeliveryId;
        if (canal == CanalNotification.IN_APP && deliveryId != null && !deliveryId.isBlank()) {
            idLivraison = deliveryId;
        } else if (idLivraison == null || idLivraison.isBlank()) {
            idLivraison = deliveryId;
        }
        return new NotificationMetier(id, destinataireId, institutionId, modele, titre, corps, idLivraison, inApp, email,
                lue, creeLe, etat, tentatives, prochaineTentative, erreur);
    }

    public boolean canalDejaLivre(CanalNotification canal) {
        return canal == CanalNotification.IN_APP ? inAppLivre : emailLivre;
    }

    public boolean livraisonsCompletes(boolean emailRequis) {
        return inAppLivre && (!emailRequis || emailLivre);
    }

    public NotificationMetier envoyee(String deliveryId) {
        String idLivraison = deliveryId == null || deliveryId.isBlank() ? kernelDeliveryId : deliveryId;
        return new NotificationMetier(id, destinataireId, institutionId, modele, titre, corps, idLivraison, inAppLivre,
                emailLivre, lue, creeLe, EtatEnvoi.ENVOYEE, tentatives + 1, null, null);
    }

    public NotificationMetier echec(String message) {
        int n = tentatives + 1;
        EtatEnvoi nouvelEtat = n >= TENTATIVES_MAX ? EtatEnvoi.ECHEC : EtatEnvoi.EN_ATTENTE;
        Instant prochaine = nouvelEtat == EtatEnvoi.ECHEC ? null
                : Instant.now().plus(Duration.ofSeconds((long) Math.pow(2, n) * 30));
        return new NotificationMetier(id, destinataireId, institutionId, modele, titre, corps, kernelDeliveryId,
                inAppLivre, emailLivre, lue, creeLe, nouvelEtat, n, prochaine, message);
    }

    public boolean aRelancer(Instant maintenant) {
        return etat == EtatEnvoi.EN_ATTENTE && (prochaineTentative == null || !prochaineTentative.isAfter(maintenant));
    }
}
