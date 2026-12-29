package com.yowyob.teachingeducation.institutions.adapter.in.web;

import com.yowyob.teachingeducation.institutions.application.port.in.GererInvitationsUseCase;
import com.yowyob.teachingeducation.institutions.application.port.in.GererInvitationsUseCase.ImportationResultat;
import com.yowyob.teachingeducation.institutions.application.port.in.GererInvitationsUseCase.InvitationAcceptee;
import com.yowyob.teachingeducation.institutions.application.port.in.GererInvitationsUseCase.InvitationCreee;
import com.yowyob.teachingeducation.institutions.application.port.in.GererInvitationsUseCase.InvitationEtat;
import com.yowyob.teachingeducation.institutions.application.port.in.GererInvitationsUseCase.InvitationListee;
import com.yowyob.teachingeducation.institutions.application.port.in.GererInvitationsUseCase.InviterCommande;
import com.yowyob.teachingeducation.institutions.application.port.in.GererInvitationsUseCase.LigneImportation;
import com.yowyob.teachingeducation.institutions.domain.EtatInvitation;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/** Routes d'administration et d'acceptation des invitations campus. */
@RestController
@RequestMapping("/api/institutions")
@Tag(name = "Invitations", description = "Invitations de membres campus (CU06-CU08)")
public class InvitationController {

    private final GererInvitationsUseCase invitations;

    public InvitationController(GererInvitationsUseCase invitations) {
        this.invitations = invitations;
    }

    @PostMapping("/{institutionId}/invitations")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Inviter un formateur, administrateur ou étudiant")
    public Mono<InvitationReponse> inviter(
            @PathVariable UUID institutionId,
            @Valid @RequestBody InviterInvitationRequete requete) {
        return invitations.inviter(new InviterCommande(
                        institutionId,
                        requete.email(),
                        requete.role(),
                        requete.programmeVersionId()))
                .map(InvitationReponse::de);
    }

    @GetMapping("/{institutionId}/invitations")
    @Operation(summary = "Lister les invitations d'une institution")
    public Mono<PageReponse<InvitationListeeReponse>> lister(
            @PathVariable UUID institutionId,
            @RequestParam(required = false) EtatInvitation etat,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return invitations.lister(institutionId, etat, PageDemandee.de(page, taille))
                .map(p -> p.map(InvitationListeeReponse::de));
    }

    @PostMapping(value = "/{institutionId}/invitations/importer", consumes = "text/csv")
    @Operation(summary = "Importer des étudiants depuis un CSV")
    public Mono<ImportationInvitationsReponse> importer(
            @PathVariable UUID institutionId,
            @RequestBody String csv) {
        return invitations.importerCsv(institutionId, csv)
                .map(ImportationInvitationsReponse::de);
    }

    @PostMapping("/{institutionId}/invitations/{invitationId}/renvoyer")
    @Operation(summary = "Renvoyer une invitation avec un nouveau jeton")
    public Mono<InvitationEtatReponse> renvoyer(
            @PathVariable UUID institutionId,
            @PathVariable UUID invitationId) {
        return invitations.renvoyer(institutionId, invitationId)
                .map(InvitationEtatReponse::de);
    }

    @PostMapping("/{institutionId}/invitations/{invitationId}/annuler")
    @Operation(summary = "Annuler une invitation en attente")
    public Mono<InvitationEtatReponse> annuler(
            @PathVariable UUID institutionId,
            @PathVariable UUID invitationId) {
        return invitations.annuler(institutionId, invitationId)
                .map(InvitationEtatReponse::de);
    }

    @PostMapping("/invitations/{jeton}/accepter")
    @Operation(summary = "Accepter une invitation avec le compte Yowyob connecté")
    public Mono<InvitationAccepteeReponse> accepter(@PathVariable String jeton) {
        return invitations.accepter(jeton)
                .map(InvitationAccepteeReponse::de);
    }

    public record InviterInvitationRequete(
            @NotBlank @Email String email,
            @NotNull RoleCampus role,
            UUID programmeVersionId) {
    }

    public record InvitationReponse(
            UUID id,
            UUID institutionId,
            String emailMasque,
            RoleCampus role,
            EtatInvitation etat,
            Instant expireLe,
            boolean echecEnvoi) {

        static InvitationReponse de(InvitationCreee invitation) {
            return new InvitationReponse(
                    invitation.id(),
                    invitation.institutionId(),
                    invitation.emailMasque(),
                    invitation.role(),
                    invitation.etat(),
                    invitation.expireLe(),
                    invitation.echecEnvoi());
        }
    }

    public record InvitationEtatReponse(
            UUID id,
            EtatInvitation etat,
            Instant expireLe,
            boolean echecEnvoi) {

        static InvitationEtatReponse de(InvitationEtat invitation) {
            return new InvitationEtatReponse(
                    invitation.id(),
                    invitation.etat(),
                    invitation.expireLe(),
                    invitation.echecEnvoi());
        }

    }

    public record InvitationListeeReponse(
            UUID id,
            String emailMasque,
            RoleCampus role,
            EtatInvitation etat,
            Instant expireLe,
            boolean echecEnvoi,
            Instant creeLe) {

        static InvitationListeeReponse de(InvitationListee invitation) {
            return new InvitationListeeReponse(
                    invitation.id(),
                    invitation.emailMasque(),
                    invitation.role(),
                    invitation.etat(),
                    invitation.expireLe(),
                    invitation.echecEnvoi(),
                    invitation.creeLe());
        }
    }

    public record InvitationAccepteeReponse(
            UUID id,
            UUID institutionId,
            RoleCampus role,
            Instant accepteeLe,
            boolean effetApplique) {

        static InvitationAccepteeReponse de(InvitationAcceptee invitation) {
            return new InvitationAccepteeReponse(
                    invitation.id(),
                    invitation.institutionId(),
                    invitation.role(),
                    invitation.accepteeLe(),
                    invitation.effetApplique());
        }
    }

    public record ImportationInvitationsReponse(List<LigneImportationReponse> elements) {

        static ImportationInvitationsReponse de(ImportationResultat resultat) {
            return new ImportationInvitationsReponse(resultat.lignes().stream()
                    .map(LigneImportationReponse::de)
                    .toList());
        }
    }

    public record LigneImportationReponse(
            int ligne,
            String emailMasque,
            EtatInvitation etat,
            String motif) {

        static LigneImportationReponse de(LigneImportation ligne) {
            return new LigneImportationReponse(
                    ligne.ligne(),
                    ligne.emailMasque(),
                    ligne.etat(),
                    ligne.motif());
        }
    }
}
