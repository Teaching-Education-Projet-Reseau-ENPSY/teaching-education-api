package com.yowyob.teachingeducation.institutions.adapter.in.web;

import com.yowyob.teachingeducation.institutions.application.port.in.GererInvitationsUseCase;
import com.yowyob.teachingeducation.institutions.application.port.in.GererInvitationsUseCase.InvitationConsultee;
import com.yowyob.teachingeducation.institutions.domain.EtatInvitation;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/** Consultation publique d'une invitation à partir du jeton. */
@RestController
@Tag(name = "Invitations", description = "Consultation publique d'une invitation")
public class InvitationPublicController {

    private final GererInvitationsUseCase invitations;

    public InvitationPublicController(GererInvitationsUseCase invitations) {
        this.invitations = invitations;
    }

    @GetMapping("/api/public/institutions/invitations/{jeton}")
    @Operation(summary = "Consulter une invitation sans connexion")
    public Mono<InvitationConsulteeReponse> consulter(@PathVariable String jeton) {
        return invitations.consulter(jeton)
                .map(InvitationConsulteeReponse::de);
    }

    public record InvitationConsulteeReponse(
            UUID id,
            UUID institutionId,
            String nomInstitution,
            String emailMasque,
            RoleCampus role,
            EtatInvitation etat,
            Instant expireLe,
            boolean echecEnvoi) {

        static InvitationConsulteeReponse de(InvitationConsultee invitation) {
            return new InvitationConsulteeReponse(
                    invitation.id(),
                    invitation.institutionId(),
                    invitation.nomInstitution(),
                    invitation.emailMasque(),
                    invitation.role(),
                    invitation.etat(),
                    invitation.expireLe(),
                    invitation.echecEnvoi());
        }
    }
}
