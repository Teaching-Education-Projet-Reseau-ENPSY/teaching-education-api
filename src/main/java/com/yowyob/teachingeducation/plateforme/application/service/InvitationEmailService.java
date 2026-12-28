package com.yowyob.teachingeducation.plateforme.application.service;

import com.yowyob.teachingeducation.kernel.KernelApiException;
import com.yowyob.teachingeducation.plateforme.application.port.in.EnvoyerInvitationEmailUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase.EnvoyerNotificationCommande;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.out.EnvoiNotificationsPort;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import com.yowyob.teachingeducation.plateforme.domain.ResultatEnvoiInvitation;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.time.Duration;
import java.util.Map;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

/**
 * Implémentation M9 du port d'entrée {@link EnvoyerInvitationEmailUseCase}.
 *
 * <p><strong>M9 est sans état pour les invitations :</strong> aucun lien ni jeton d'invitation
 * n'est enregistré en base ou dans les journaux. Le service tente l'envoi via
 * {@code EnvoiNotificationsPort.livrerParAdresse}, réessaie sur les erreurs transitoires du
 * Kernel (502 / 503 / 504 / coupure réseau) avec backoff exponentiel borné, puis renvoie un
 * {@link ResultatEnvoiInvitation} à M3.</p>
 *
 * <p>En cas d'échec définitif, une notification in-app est envoyée à l'administrateur via
 * {@link NotifierUseCase} avec le modèle {@link ModeleNotification#INVITATION_ECHEC}.
 * Une erreur sur cette alerte elle-même ne masque jamais le résultat renvoyé à M3.</p>
 */
@Service
public class InvitationEmailService implements EnvoyerInvitationEmailUseCase {

    private static final Logger JOURNAL = LoggerFactory.getLogger(InvitationEmailService.class);

    /** Nombre maximum de tentatives (1 initiale + RETRIES relances). */
    static final int TENTATIVES_MAX = 3;
    private static final int RETRIES = TENTATIVES_MAX - 1;
    private static final Duration PREMIERE_ATTENTE = Duration.ofSeconds(1);

    private static final Pattern REGEX_EMAIL =
            Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final EnvoiNotificationsPort envoi;
    private final NotifierUseCase notifications;

    public InvitationEmailService(EnvoiNotificationsPort envoi, NotifierUseCase notifications) {
        this.envoi = envoi;
        this.notifications = notifications;
    }

    @Override
    public Mono<ResultatEnvoiInvitation> envoyerInvitationEmail(EnvoyerInvitationEmailCommande commande) {
        if (commande.recipientAddress() == null || commande.recipientAddress().isBlank()
                || !REGEX_EMAIL.matcher(commande.recipientAddress()).matches()) {
            return Mono.error(new Erreurs.RequeteInvalide("INVITATION_INVALIDE",
                    "recipientAddress doit être une adresse e-mail valide."));
        }
        if (commande.administrateurId() == null || commande.administrateurId().isBlank()) {
            return Mono.error(new Erreurs.RequeteInvalide("INVITATION_INVALIDE",
                    "administrateurId est obligatoire pour alerter en cas d'échec."));
        }
        if (commande.titre() == null || commande.titre().isBlank()) {
            return Mono.error(new Erreurs.RequeteInvalide("INVITATION_INVALIDE",
                    "Le titre de l'e-mail est obligatoire."));
        }

        String recipientMasque = masquerEmail(commande.recipientAddress());

        return Mono.defer(() -> envoi.livrerParAdresse(
                        commande.recipientAddress(),
                        ModeleNotification.INVITATION_MEMBRE,
                        commande.titre(),
                        commande.corps(),
                        commande.variables()))
                .retryWhen(Retry.backoff(RETRIES, PREMIERE_ATTENTE)
                        .filter(InvitationEmailService::estTransitoire)
                        .onRetryExhaustedThrow((spec, signal) -> signal.failure()))
                .map(deliveryId -> {
                    JOURNAL.debug("Invitation e-mail envoyée vers {} — deliveryId {}.",
                            recipientMasque, deliveryId);
                    return (ResultatEnvoiInvitation) new ResultatEnvoiInvitation.Succes(deliveryId, recipientMasque);
                })
                .onErrorResume(e -> {
                    JOURNAL.warn("Envoi invitation vers {} définitivement échoué après {} tentative(s) : {}",
                            recipientMasque, TENTATIVES_MAX, e.toString());
                    ResultatEnvoiInvitation.Echec echec = new ResultatEnvoiInvitation.Echec(
                            recipientMasque, raisonSure(e));
                    return alerterAdministrateur(commande, echec)
                            .thenReturn((ResultatEnvoiInvitation) echec);
                });
    }

    private Mono<Void> alerterAdministrateur(EnvoyerInvitationEmailCommande commande,
            ResultatEnvoiInvitation.Echec echec) {
        JOURNAL.error(
                "Échec définitif invitation vers {} (institution {}) — alerte administrateur {}.",
                echec.recipientMasque(), commande.institutionId(), commande.administrateurId());
        String corps = "L'e-mail d'invitation vers " + echec.recipientMasque()
                + " (institution " + commande.institutionId()
                + ") a définitivement échoué. Veuillez renvoyer l'invitation manuellement"
                + " avec un nouveau jeton.";
        EnvoyerNotificationCommande alerte = new EnvoyerNotificationCommande(
                commande.administrateurId(),
                commande.institutionId(),
                ModeleNotification.INVITATION_ECHEC,
                "Échec définitif d'une invitation e-mail",
                corps,
                Map.of("recipientMasque", echec.recipientMasque(),
                        "raisonSure", echec.raisonSure()));
        return Mono.defer(() -> {
            Mono<?> envoyerMono = notifications.envoyer(alerte);
            if (envoyerMono == null) {
                JOURNAL.warn("NotifierUseCase.envoyer a renvoyé null pour l'alerte administrateur {}.",
                        commande.administrateurId());
                return Mono.empty();
            }
            return envoyerMono
                    .doOnError(e -> JOURNAL.warn(
                            "Impossible d'alerter l'administrateur {} pour invitation vers {} : {}",
                            commande.administrateurId(), echec.recipientMasque(), e.toString()))
                    .onErrorComplete();
        }).then();
    }

    /**
     * Vrai si l'erreur est transitoire (réseau ou Kernel surchargé) et qu'un retry a du sens.
     * Les erreurs définitives (4xx, 502 avec errorCode métier) ne sont pas retentées.
     */
    static boolean estTransitoire(Throwable e) {
        if (e instanceof KernelApiException kae) {
            int s = kae.status();
            return s == 503 || s == 504 || s == 502;
        }
        return e instanceof WebClientRequestException;
    }

    /** Raison d'échec sans données sensibles (pas d'adresse brute, pas de jeton). */
    static String raisonSure(Throwable e) {
        if (e instanceof KernelApiException kae) {
            return kae.code() != null ? kae.code() : "KERNEL_" + kae.status();
        }
        if (e instanceof WebClientRequestException) {
            return "KERNEL_INACCESSIBLE";
        }
        String nom = e.getClass().getSimpleName();
        return nom.isBlank() ? "ERREUR_INCONNUE" : nom;
    }

    /** Masque la partie locale de l'adresse pour ne pas journaliser de données sensibles. */
    static String masquerEmail(String adresse) {
        if (adresse == null) {
            return "(null)";
        }
        int at = adresse.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        String local = adresse.substring(0, at);
        String domaine = adresse.substring(at);
        if (local.length() <= 2) {
            return "**" + domaine;
        }
        return local.charAt(0) + "*".repeat(local.length() - 2) + local.charAt(local.length() - 1) + domaine;
    }
}
