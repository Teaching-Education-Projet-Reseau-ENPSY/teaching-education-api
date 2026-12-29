package com.yowyob.teachingeducation.institutions.domain;

import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/** Invitation à rejoindre une institution avec un jeton d'usage unique. */
public record Invitation(
        UUID id,
        UUID institutionId,
        String email,
        RoleCampus role,
        UUID programmeVersionId,
        EtatInvitation etat,
        Instant expireLe,
        String empreinteJeton,
        Instant creeLe,
        Instant modifieeLe,
        Instant accepteeLe,
        String accepteePar,
        Instant envoiLe,
        String kernelDeliveryId,
        String echecEnvoiRaison) {

    public static final Duration VALIDITE = Duration.ofDays(7);

    public Invitation {
        if (id == null || institutionId == null || role == null || etat == null
                || expireLe == null || creeLe == null || modifieeLe == null) {
            throw new IllegalArgumentException("Identifiant, institution, rôle, état et dates sont obligatoires.");
        }
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
        if (email == null || email.isBlank() || !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new IllegalArgumentException("L'e-mail invité est invalide.");
        }
        if (role == RoleCampus.ETUDIANT && programmeVersionId == null) {
            throw new IllegalArgumentException("Une invitation étudiant exige programmeVersionId.");
        }
        if (role != RoleCampus.ETUDIANT && programmeVersionId != null) {
            throw new IllegalArgumentException("programmeVersionId est réservé aux invitations étudiant.");
        }
        if (empreinteJeton == null || !empreinteJeton.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("L'empreinte du jeton d'invitation est invalide.");
        }
    }

    public static Invitation creer(
            UUID institutionId,
            String email,
            RoleCampus role,
            UUID programmeVersionId,
            String empreinteJeton,
            Instant maintenant) {
        return new Invitation(
                UUID.randomUUID(),
                institutionId,
                email,
                role,
                programmeVersionId,
                EtatInvitation.EN_ATTENTE,
                maintenant.plus(VALIDITE),
                empreinteJeton,
                maintenant,
                maintenant,
                null,
                null,
                null,
                null,
                null);
    }

    public Invitation renvoyer(String nouvelleEmpreinte, Instant maintenant) {
        if (etat == EtatInvitation.ACCEPTEE || etat == EtatInvitation.ANNULEE) {
            throw new IllegalStateException("Une invitation acceptée ou annulée ne peut pas être renvoyée.");
        }
        return new Invitation(
                id, institutionId, email, role, programmeVersionId,
                EtatInvitation.EN_ATTENTE,
                maintenant.plus(VALIDITE),
                nouvelleEmpreinte,
                creeLe,
                maintenant,
                null,
                null,
                null,
                null,
                null);
    }

    public Invitation accepter(String utilisateurId, Instant maintenant) {
        if (etat != EtatInvitation.EN_ATTENTE) {
            throw new IllegalStateException("Seule une invitation en attente peut être acceptée.");
        }
        return new Invitation(
                id, institutionId, email, role, programmeVersionId,
                EtatInvitation.ACCEPTEE,
                expireLe,
                empreinteJeton,
                creeLe,
                maintenant,
                maintenant,
                utilisateurId,
                envoiLe,
                kernelDeliveryId,
                echecEnvoiRaison);
    }

    public Invitation annuler(Instant maintenant) {
        if (etat != EtatInvitation.EN_ATTENTE) {
            throw new IllegalStateException("Seule une invitation en attente peut être annulée.");
        }
        return new Invitation(
                id, institutionId, email, role, programmeVersionId,
                EtatInvitation.ANNULEE,
                expireLe,
                empreinteJeton,
                creeLe,
                maintenant,
                accepteeLe,
                accepteePar,
                envoiLe,
                kernelDeliveryId,
                echecEnvoiRaison);
    }

    public Invitation expirer(Instant maintenant) {
        if (etat != EtatInvitation.EN_ATTENTE) {
            return this;
        }
        return new Invitation(
                id, institutionId, email, role, programmeVersionId,
                EtatInvitation.EXPIRE,
                expireLe,
                empreinteJeton,
                creeLe,
                maintenant,
                accepteeLe,
                accepteePar,
                envoiLe,
                kernelDeliveryId,
                echecEnvoiRaison);
    }

    public Invitation envoiReussi(String deliveryId, Instant maintenant) {
        return new Invitation(
                id, institutionId, email, role, programmeVersionId,
                etat,
                expireLe,
                empreinteJeton,
                creeLe,
                maintenant,
                accepteeLe,
                accepteePar,
                maintenant,
                deliveryId,
                null);
    }

    public Invitation envoiEchoue(String raison, Instant maintenant) {
        return new Invitation(
                id, institutionId, email, role, programmeVersionId,
                etat,
                expireLe,
                empreinteJeton,
                creeLe,
                maintenant,
                accepteeLe,
                accepteePar,
                maintenant,
                null,
                raison);
    }

    public boolean expiree(Instant maintenant) {
        return !maintenant.isBefore(expireLe);
    }
}
