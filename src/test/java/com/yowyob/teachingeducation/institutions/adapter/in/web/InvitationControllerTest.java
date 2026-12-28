package com.yowyob.teachingeducation.institutions.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.yowyob.teachingeducation.institutions.application.port.in.GererInvitationsUseCase;
import com.yowyob.teachingeducation.institutions.application.port.in.GererInvitationsUseCase.InvitationConsultee;
import com.yowyob.teachingeducation.institutions.application.port.in.GererInvitationsUseCase.InvitationCreee;
import com.yowyob.teachingeducation.institutions.domain.EtatInvitation;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

class InvitationControllerTest {

    private WebTestClient client;
    private GererInvitationsUseCase invitations;
    private UUID institutionId;

    @BeforeEach
    void preparer() {
        invitations = mock(GererInvitationsUseCase.class);
        institutionId = UUID.randomUUID();
        client = WebTestClient.bindToController(
                        new InvitationController(invitations),
                        new InvitationPublicController(invitations))
                .build();
    }

    @Test
    void creationInvitationRetourneLeResumeSansJeton() {
        when(invitations.inviter(any())).thenReturn(Mono.just(new InvitationCreee(
                UUID.randomUUID(),
                institutionId,
                "i***e@exemple.test",
                RoleCampus.FORMATEUR,
                EtatInvitation.EN_ATTENTE,
                Instant.parse("2027-01-04T12:00:00Z"),
                false)));

        client.post().uri("/api/institutions/{institutionId}/invitations", institutionId)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of(
                        "email", "invite@exemple.test",
                        "role", "FORMATEUR"))
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.emailMasque").isEqualTo("i***e@exemple.test")
                .jsonPath("$.role").isEqualTo("FORMATEUR")
                .jsonPath("$.etat").isEqualTo("EN_ATTENTE")
                .jsonPath("$.jeton").doesNotExist();
    }

    @Test
    void consultationPubliqueRetourneInstitutionEtEmailMasque() {
        when(invitations.consulter("jeton-1")).thenReturn(Mono.just(new InvitationConsultee(
                UUID.randomUUID(),
                institutionId,
                "ISL",
                "i***e@exemple.test",
                RoleCampus.ETUDIANT,
                EtatInvitation.EN_ATTENTE,
                Instant.parse("2027-01-04T12:00:00Z"),
                false)));

        client.get().uri("/api/public/institutions/invitations/{jeton}", "jeton-1")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.nomInstitution").isEqualTo("ISL")
                .jsonPath("$.emailMasque").isEqualTo("i***e@exemple.test")
                .jsonPath("$.role").isEqualTo("ETUDIANT")
                .jsonPath("$.jeton").doesNotExist();
    }
}
