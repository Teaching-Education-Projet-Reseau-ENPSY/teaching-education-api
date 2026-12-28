package com.yowyob.teachingeducation.acces.application.service;

import com.yowyob.teachingeducation.acces.application.port.in.AutoriserReleveVendeurUseCase;
import com.yowyob.teachingeducation.institutions.application.port.in.LireOrganisationInstitutionUseCase;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class ReleveVendeurAccesService implements AutoriserReleveVendeurUseCase {

    private final LireOrganisationInstitutionUseCase organisations;
    private final GererAutorisationsUseCase autorisations;

    public ReleveVendeurAccesService(LireOrganisationInstitutionUseCase organisations,
            GererAutorisationsUseCase autorisations) {
        this.organisations = organisations;
        this.autorisations = autorisations;
    }

    @Override
    public Mono<Void> exiger(String utilisateurId, String organisationSession, boolean administrateurPlateforme,
            String vendeurId) {
        if (administrateurPlateforme || vendeurId.equals(utilisateurId)) {
            return Mono.empty();
        }
        return organisations.institutionDeOrganisation(vendeurId)
                .map(Optional::of)
                .defaultIfEmpty(Optional.empty())
                .flatMap(institution -> institution.isPresent()
                        ? administrateurDe(utilisateurId, institution.get())
                        : proprietaireDeSonOrganisation(organisationSession, vendeurId));
    }

    /** Organisation d'une institution : seul son administrateur lit le relevé, pas un simple membre. */
    private Mono<Void> administrateurDe(String utilisateurId, UUID institutionId) {
        return autorisations.rolesDans(utilisateurId, institutionId)
                .flatMap(roles -> roles.contains(RoleCampus.ADMINISTRATEUR)
                        ? Mono.<Void>empty()
                        : Mono.<Void>error(new Erreurs.AccesRefuse()));
    }

    /** Organisation qui n'appartient à aucune institution : personnelle, donc celle du formateur connecté. */
    private Mono<Void> proprietaireDeSonOrganisation(String organisationSession, String vendeurId) {
        return vendeurId.equals(organisationSession)
                ? Mono.<Void>empty()
                : Mono.<Void>error(new Erreurs.AccesRefuse());
    }
}
