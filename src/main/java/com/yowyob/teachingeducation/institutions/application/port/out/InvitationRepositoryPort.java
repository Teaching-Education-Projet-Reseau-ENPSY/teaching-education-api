package com.yowyob.teachingeducation.institutions.application.port.out;

import com.yowyob.teachingeducation.institutions.domain.Invitation;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Persistance des invitations à rejoindre une institution. */
public interface InvitationRepositoryPort {

    Mono<Boolean> existeParEmail(UUID institutionId, String email);

    Mono<Invitation> creer(Invitation invitation);

    Mono<Invitation> trouver(UUID invitationId);

    Mono<Invitation> trouverParEmpreinte(String empreinteJeton);

    Mono<Invitation> renvoyer(UUID invitationId, String nouvelleEmpreinte, Instant expireLe, Instant maintenant);

    Mono<Void> marquerEnvoiReussi(UUID invitationId, String kernelDeliveryId, Instant maintenant);

    Mono<Void> marquerEnvoiEchoue(UUID invitationId, String raison, Instant maintenant);

    Mono<Boolean> accepterSiEnAttente(UUID invitationId, String utilisateurId, Instant maintenant);

    Mono<Boolean> annulerSiEnAttente(UUID invitationId, Instant maintenant);

    Mono<Void> expirerSiEnAttente(UUID invitationId, Instant maintenant);
}
