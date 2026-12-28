package com.yowyob.teachingeducation.institutions.application.port.out;

import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import java.time.Instant;
import java.util.UUID;

/** Charge de {@code institutions.invitation.acceptee}. */
public record InvitationAccepteeCharge(
        UUID invitationId,
        UUID institutionId,
        String utilisateurId,
        RoleCampus role,
        UUID programmeVersionId,
        Instant accepteeLe) {
}
