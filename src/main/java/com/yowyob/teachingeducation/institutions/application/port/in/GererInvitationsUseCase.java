package com.yowyob.teachingeducation.institutions.application.port.in;

import com.yowyob.teachingeducation.institutions.domain.EtatInvitation;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Cas d'utilisation des invitations de comptes campus (CU06-CU08). */
public interface GererInvitationsUseCase {

    Mono<InvitationCreee> inviter(InviterCommande commande);

    Mono<InvitationConsultee> consulter(String jeton);

    Mono<InvitationAcceptee> accepter(String jeton);

    Mono<InvitationEtat> renvoyer(UUID institutionId, UUID invitationId);

    Mono<InvitationEtat> annuler(UUID institutionId, UUID invitationId);

    Mono<ImportationResultat> importerCsv(UUID institutionId, String csv);

    record InviterCommande(
            UUID institutionId,
            String email,
            RoleCampus role,
            UUID programmeVersionId) {
    }

    record InvitationCreee(
            UUID id,
            UUID institutionId,
            String emailMasque,
            RoleCampus role,
            EtatInvitation etat,
            Instant expireLe,
            boolean echecEnvoi) {
    }

    record InvitationConsultee(
            UUID id,
            UUID institutionId,
            String nomInstitution,
            String emailMasque,
            RoleCampus role,
            EtatInvitation etat,
            Instant expireLe,
            boolean echecEnvoi) {
    }

    record InvitationAcceptee(
            UUID id,
            UUID institutionId,
            RoleCampus role,
            Instant accepteeLe,
            boolean effetApplique) {
    }

    record InvitationEtat(UUID id, EtatInvitation etat, Instant expireLe, boolean echecEnvoi) {
    }

    record ImportationResultat(List<LigneImportation> lignes) {
    }

    record LigneImportation(int ligne, String emailMasque, EtatInvitation etat, String motif) {
    }
}
