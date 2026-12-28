package com.yowyob.teachingeducation.institutions.adapter.out.kernel;

import com.yowyob.teachingeducation.institutions.application.port.out.OrganisationKernelPort;
import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.kernel.KernelClientProperties;
import com.yowyob.teachingeducation.kernel.OrganizationKernelClient;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Adaptateur du core ORGANIZATION du Kernel Yowyob pour les institutions.
 */
@Component
class OrganisationKernelAdapter implements OrganisationKernelPort {

    private static final Logger LOGGER = LoggerFactory.getLogger(OrganisationKernelAdapter.class);

    private final OrganizationKernelClient organisations;
    private final KernelClientProperties proprietes;

    OrganisationKernelAdapter(OrganizationKernelClient organisations, KernelClientProperties proprietes) {
        this.organisations = organisations;
        this.proprietes = proprietes;
    }

    @Override
    public Mono<String> creerOrganisation(Institution institution, KernelAppel appel) {
        if (!proprietes.cleConfiguree()) {
            LOGGER.debug("Clé Kernel absente : création de l'organisation Kernel ignorée pour {}", institution.code());
            return Mono.empty();
        }
        return Mono.defer(() -> organisations.post("", corpsCreation(institution), Map.class, appel)
                .mapNotNull(OrganisationKernelAdapter::extraireId));
    }

    @Override
    public Mono<Void> approuver(String organisationKernelId) {
        return appelerTransition(organisationKernelId, "/approve", Map.of());
    }

    @Override
    public Mono<Void> refuser(String organisationKernelId, String motif) {
        return appelerTransition(organisationKernelId, "/reject", Map.of("reason", motif));
    }

    @Override
    public Mono<Void> suspendre(String organisationKernelId, String motif) {
        return appelerTransition(organisationKernelId, "/suspend", Map.of("reason", motif));
    }

    @Override
    public Mono<Void> retablir(String organisationKernelId) {
        return appelerTransition(organisationKernelId, "/reopen", Map.of());
    }

    @Override
    public Mono<Void> fermer(String organisationKernelId, String motif) {
        return appelerTransition(organisationKernelId, "/close", Map.of("reason", motif));
    }

    private Mono<Void> appelerTransition(String organisationKernelId, String suffixe, Map<String, Object> corps) {
        if (!proprietes.cleConfiguree() || organisationKernelId == null || organisationKernelId.isBlank()) {
            return Mono.empty();
        }
        return organisations.post("/" + organisationKernelId + suffixe, corps).then();
    }

    private static String extraireId(Map<?, ?> reponse) {
        if (reponse == null) {
            return null;
        }
        Object id = reponse.get("id");
        if (id == null) {
            id = reponse.get("organizationId");
        }
        if (id == null && reponse.get("data") instanceof Map<?, ?> data) {
            id = data.get("id");
        }
        return id == null ? null : id.toString();
    }

    static Map<String, Object> corpsCreation(Institution institution) {
        return corpsCreation(
                institution.creePar(),
                institution.code(),
                institution.nom(),
                institution.emailInstitutionnel());
    }

    static Map<String, Object> corpsCreation(
            String businessActorId, String code, String nom, String emailInstitutionnel) {
        exigerValeur(businessActorId, "businessActorId");
        exigerValeur(code, "code");
        exigerValeur(nom, "nom");

        Map<String, Object> corps = new HashMap<>();
        corps.put("businessActorId", businessActorId);
        corps.put("code", code);
        corps.put("service", "EDUCATION");
        corps.put("shortName", nom);
        corps.put("longName", nom);
        if (emailInstitutionnel != null && !emailInstitutionnel.isBlank()) {
            corps.put("email", emailInstitutionnel);
        }
        return corps;
    }

    private static void exigerValeur(String valeur, String champ) {
        if (valeur == null || valeur.isBlank()) {
            throw new Erreurs.RegleMetier(
                    "ORGANISATION_INCOMPLETE",
                    "La création de l'organisation Kernel exige une valeur pour " + champ + ".");
        }
    }
}
