package com.yowyob.teachingeducation.vente.adapter.out.institutions;

import com.yowyob.teachingeducation.institutions.application.port.in.LireOrganisationInstitutionUseCase;
import com.yowyob.teachingeducation.vente.application.port.out.OrganisationsPort;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Organisations des institutions, par les ports d'entrée du module institutions (M3).
 *
 * <p>La lecture « institution → organisationKernelId » est demandée à M3 (Arron) : en attendant, elle
 * renvoie vide et les cours d'une institution ne peuvent pas encore être vendus (422
 * {@code VENDEUR_SANS_PORTEFEUILLE}). Une fois le port exposé, seule
 * {@link #organisationDeLInstitution(UUID)} change.
 */
@Component
class OrganisationsInstitutions implements OrganisationsPort {

    private static final Logger JOURNAL = LoggerFactory.getLogger(OrganisationsInstitutions.class);

    private final LireOrganisationInstitutionUseCase institutions;
    private final AtomicBoolean signale = new AtomicBoolean();

    OrganisationsInstitutions(LireOrganisationInstitutionUseCase institutions) {
        this.institutions = institutions;
    }

    @Override
    public Mono<String> organisationDeLInstitution(UUID institutionId) {
        if (signale.compareAndSet(false, true)) {
            JOURNAL.warn("Module vente : l'organisation Kernel d'une institution n'est pas encore lisible (port de M3 "
                    + "attendu) ; les cours d'institution ne sont pas vendables pour le moment.");
        }
        return Mono.empty();
    }

    @Override
    public Mono<Boolean> estUneInstitution(String organisationId) {
        return institutions.institutionDeOrganisation(organisationId).hasElement();
    }
}
