package com.yowyob.teachingeducation.campus.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.yowyob.teachingeducation.campus.application.port.in.GererProgrammesUseCase.NouvelleVersionCommande;
import com.yowyob.teachingeducation.campus.application.port.out.ProgrammeCoursRepositoryPort;
import com.yowyob.teachingeducation.campus.application.port.out.ProgrammeRepositoryPort;
import com.yowyob.teachingeducation.campus.application.service.ProgrammeCoursService;
import com.yowyob.teachingeducation.campus.application.service.ProgrammeService;
import com.yowyob.teachingeducation.campus.domain.Programme;
import com.yowyob.teachingeducation.campus.domain.ProgrammeCours;
import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterUnitesUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterUnitesUseCase.UniteCatalogue;
import com.yowyob.teachingeducation.catalogue.domain.TypeUnite;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteInstitution;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.securite.UtilisateurCourant;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class ProgrammeCoursServiceTest {

    private final UUID institutionId = UUID.randomUUID();
    private final UUID autreInstitutionId = UUID.randomUUID();
    private final String adminId = "admin-1";

    private ContexteRequete mockContexteAdmin() {
        ContexteRequete contexte = mock(ContexteRequete.class);
        UtilisateurCourant admin = mock(UtilisateurCourant.class);
        when(admin.id()).thenReturn(adminId);
        ContexteInstitution ctx = new ContexteInstitution(institutionId, admin, Set.of(RoleCampus.ADMINISTRATEUR));
        when(contexte.institution(RoleCampus.ADMINISTRATEUR)).thenReturn(Mono.just(ctx));
        return contexte;
    }

    @Test
    void refuserCoursAutreInstitution() {
        ContexteRequete contexte = mockContexteAdmin();
        ProgrammeRepositoryPort programmes = mock(ProgrammeRepositoryPort.class);
        ProgrammeCoursRepositoryPort liens = mock(ProgrammeCoursRepositoryPort.class);
        ConsulterUnitesUseCase catalogue = mock(ConsulterUnitesUseCase.class);

        Programme brouillon = Programme.nouveau(institutionId, "Licence Info", "2026-2027");
        UUID coursId = UUID.randomUUID();
        UniteCatalogue uniteAutreInst = new UniteCatalogue(
                UUID.randomUUID(), coursId, 1, autreInstitutionId, "auteur-1",
                TypeUnite.VIDEO, true, false, 10, false);

        when(programmes.trouver(brouillon.id(), institutionId)).thenReturn(Mono.just(brouillon));
        when(catalogue.unitesDuCours(coursId)).thenReturn(Flux.just(uniteAutreInst));

        ProgrammeCoursService service = new ProgrammeCoursService(contexte, programmes, liens, catalogue);

        assertThatThrownBy(() -> service.ajouterCours(brouillon.id(), coursId).block())
                .isInstanceOf(Erreurs.RegleMetier.class)
                .hasMessageContaining("n'appartient pas à cette institution")
                .isNotNull();

        verify(liens, never()).enregistrer(any());
    }

    @Test
    void refuserModificationProgrammePublie() {
        ContexteRequete contexte = mockContexteAdmin();
        ProgrammeRepositoryPort programmes = mock(ProgrammeRepositoryPort.class);
        ProgrammeCoursRepositoryPort liens = mock(ProgrammeCoursRepositoryPort.class);
        ConsulterUnitesUseCase catalogue = mock(ConsulterUnitesUseCase.class);

        Programme publie = Programme.nouveau(institutionId, "Licence Info", "2026-2027").publier();
        UUID coursId = UUID.randomUUID();

        when(programmes.trouver(publie.id(), institutionId)).thenReturn(Mono.just(publie));

        ProgrammeCoursService service = new ProgrammeCoursService(contexte, programmes, liens, catalogue);

        assertThatThrownBy(() -> service.ajouterCours(publie.id(), coursId).block())
                .isInstanceOf(Erreurs.RegleMetier.class);

        assertThatThrownBy(() -> service.retirerCours(publie.id(), coursId).block())
                .isInstanceOf(Erreurs.RegleMetier.class);

        verify(liens, never()).enregistrer(any());
        verify(liens, never()).supprimer(any(), any(), any());
    }

    @Test
    void recopierLiensCoursDansNouvelleVersion() {
        ContexteRequete contexte = mockContexteAdmin();
        ProgrammeRepositoryPort programmes = mock(ProgrammeRepositoryPort.class);
        ProgrammeCoursRepositoryPort liens = mock(ProgrammeCoursRepositoryPort.class);
        GererAutorisationsUseCase autorisations = mock(GererAutorisationsUseCase.class);
        TransactionalOperator tx = mock(TransactionalOperator.class);

        when(tx.transactional(any(Mono.class))).thenAnswer(inv -> inv.getArgument(0));

        Programme source = Programme.nouveau(institutionId, "Licence Info", "2026-2027").publier();
        UUID coursId = UUID.randomUUID();
        ProgrammeCours lienSource = ProgrammeCours.nouveau(institutionId, source.id(), coursId);

        when(programmes.trouver(source.id(), institutionId)).thenReturn(Mono.just(source));
        when(programmes.existeVersion(any(), any(), any(Integer.class))).thenReturn(Mono.just(false));
        when(programmes.enregistrer(any(Programme.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(programmes.listerUes(source.id(), institutionId)).thenReturn(Flux.empty());
        when(liens.listerParProgramme(source.id(), institutionId)).thenReturn(Flux.just(lienSource));
        when(liens.enregistrer(any(ProgrammeCours.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        ProgrammeService service = new ProgrammeService(contexte, programmes, liens, autorisations, tx);

        Programme nouvelleVersion = service
                .creerNouvelleVersion(source.id(), new NouvelleVersionCommande("Licence Info v2", "2027-2028"))
                .block();

        assertThat(nouvelleVersion).isNotNull();
        verify(liens).enregistrer(any(ProgrammeCours.class));
    }
}