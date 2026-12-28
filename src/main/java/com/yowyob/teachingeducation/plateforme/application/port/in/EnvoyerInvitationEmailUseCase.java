package com.yowyob.teachingeducation.plateforme.application.port.in;

import com.yowyob.teachingeducation.plateforme.domain.ResultatEnvoiInvitation;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Port d'entrée M9 — invitation par e-mail (CU08 : comptes campus par invitation).
 *
 * <p>M3 (institutions) appelle ce port pour envoyer ou renvoyer un e-mail d'invitation à une
 * adresse brute ({@code recipientAddress}) d'une personne qui n'a pas encore de compte Yowyob.</p>
 *
 * <p><strong>M9 est sans état pour les invitations :</strong> il tente l'envoi avec retry borné
 * sur les erreurs transitoires du Kernel et renvoie immédiatement le résultat à M3. Aucun lien
 * ni jeton n'est enregistré en base. En cas d'échec définitif :</p>
 * <ul>
 *   <li>M9 renvoie {@link ResultatEnvoiInvitation.Echec} à M3, qui marque l'invitation
 *       « envoi échoué » ;</li>
 *   <li>M9 envoie une notification in-app à {@code administrateurId} avec le modèle
 *       {@code INVITATION_ECHEC} ;</li>
 *   <li>L'administrateur renvoie l'invitation avec un nouveau jeton (CU08, exception 2a).</li>
 * </ul>
 *
 * <h2>Contrat pour M3</h2>
 * <p>Enchaînez l'appel dans votre flux réactif :</p>
 * <pre>{@code
 * invitations.envoyerInvitationEmail(commande)
 *     .flatMap(resultat -> switch (resultat) {
 *         case ResultatEnvoiInvitation.Succes s ->
 *             invitationRepo.marquerEnvoyee(invitation.id(), s.kernelDeliveryId());
 *         case ResultatEnvoiInvitation.Echec e ->
 *             invitationRepo.marquerEchouee(invitation.id(), e.raisonSure());
 *     });
 * }</pre>
 */
public interface EnvoyerInvitationEmailUseCase {

    /**
     * Déclenche l'envoi d'un e-mail d'invitation vers {@code recipientAddress}.
     *
     * <p>Retourne toujours un résultat ({@link ResultatEnvoiInvitation.Succes} ou
     * {@link ResultatEnvoiInvitation.Echec}) sans propager d'exception liée au transport.
     * Seules les erreurs de validation de la commande propagent une exception.</p>
     *
     * @param commande les paramètres de l'invitation
     * @return le résultat de la tentative d'envoi
     */
    Mono<ResultatEnvoiInvitation> envoyerInvitationEmail(EnvoyerInvitationEmailCommande commande);

    /**
     * Paramètres de l'invitation.
     *
     * @param recipientAddress adresse e-mail brute du destinataire (obligatoire, format valide)
     * @param institutionId    identifiant de l'institution qui invite (obligatoire)
     * @param administrateurId identifiant Yowyob de l'administrateur qui initie l'invitation ;
     *                         reçoit une notification {@code INVITATION_ECHEC} en cas d'échec
     *                         définitif (obligatoire)
     * @param titre            sujet de l'e-mail (obligatoire)
     * @param corps            corps texte de l'e-mail (peut être vide ou null, le template Kernel
     *                         s'en charge)
     * @param variables        variables de personnalisation passées au moteur de template Kernel ;
     *                         ne jamais inclure de jeton ou lien brut dans {@code corps} —
     *                         passez-les dans {@code variables} pour que le moteur les insère
     *                         côté rendu ; ils ne sont alors ni journalisés ni stockés en base
     */
    record EnvoyerInvitationEmailCommande(
            String recipientAddress,
            UUID institutionId,
            String administrateurId,
            String titre,
            String corps,
            Map<String, String> variables) {
    }
}
