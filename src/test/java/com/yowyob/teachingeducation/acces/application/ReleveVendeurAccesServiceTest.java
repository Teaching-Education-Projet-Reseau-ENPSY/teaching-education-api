package com.yowyob.teachingeducation.acces.application;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.yowyob.teachingeducation.acces.application.service.ReleveVendeurAccesService;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import reactor.core.publisher.Mono;

class ReleveVendeurAccesServiceTest {

    private static final UUID INSTITUTION_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID INSTITUTION_B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final String ORG_ISL = "org-isl";
    private static final String ORG_PERSO_PAUL = "org-perso-paul";

    /** Rôles : « admin » administre A, « membre » est étudiant de A, « adminB » administre B. */
    private final Map<String, Map<UUID, Set<RoleCampus>>> roles = Map.of(
            "admin", Map.of(INSTITUTION_A, Set.of(RoleCampus.ADMINISTRATEUR)),
            "membre", Map.of(INSTITUTION_A, Set.of(RoleCampus.ETUDIANT)),
            "adminB", Map.of(INSTITUTION_B, Set.of(RoleCampus.ADMINISTRATEUR)));

    private final GererAutorisationsUseCase autorisations = Mockito.mock(GererAutorisationsUseCase.class);
    private final ReleveVendeurAccesService service = new ReleveVendeurAccesService(
            org -> ORG_ISL.equals(org) ? Mono.just(INSTITUTION_A) : Mono.empty(), autorisations);

    ReleveVendeurAccesServiceTest() {
        Mockito.when(autorisations.rolesDans(Mockito.anyString(), Mockito.any(UUID.class))).thenAnswer(inv -> Mono.just(
                roles.getOrDefault(inv.<String>getArgument(0), Map.of())
                        .getOrDefault(inv.<UUID>getArgument(1), Set.of())));
    }

    private void accepte(String utilisateur, String organisationSession, boolean adminPlateforme, String vendeur) {
        assertDoesNotThrow(() -> service.exiger(utilisateur, organisationSession, adminPlateforme, vendeur).block());
    }

    private void refuse(String utilisateur, String organisationSession, boolean adminPlateforme, String vendeur) {
        assertThrows(Erreurs.AccesRefuse.class,
                () -> service.exiger(utilisateur, organisationSession, adminPlateforme, vendeur).block());
    }

    @Test
    void lAdministrateurDeLaPlateformeLitTout() {
        accepte("root", null, true, ORG_ISL);
        accepte("root", null, true, ORG_PERSO_PAUL);
    }

    @Test
    void lAdministrateurDeLInstitutionLitLeReleveDeSonOrganisation() {
        accepte("admin", ORG_ISL, false, ORG_ISL);
        accepte("admin", null, false, ORG_ISL);
    }

    @Test
    void unMembreNonAdministrateurEstRefuseMemeConnecteDansLOrganisation() {
        refuse("membre", ORG_ISL, false, ORG_ISL);
        refuse("membre", null, false, ORG_ISL);
    }

    @Test
    void lAdministrateurDUneAutreInstitutionEstRefuse() {
        refuse("adminB", "org-b", false, ORG_ISL);
    }

    @Test
    void leFormateurLitSonOrganisationPersonnelle() {
        accepte("paul", ORG_PERSO_PAUL, false, ORG_PERSO_PAUL);
        accepte("paul", null, false, "paul");
    }

    @Test
    void personneNeLitLOrganisationPersonnelleDUnAutre() {
        refuse("marie", "org-perso-marie", false, ORG_PERSO_PAUL);
        refuse("marie", null, false, ORG_PERSO_PAUL);
    }
}
