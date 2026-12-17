package com.yowyob.teachingeducation.institutions.adapter.in.evenement;

import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionRepositoryPort;
import com.yowyob.teachingeducation.institutions.application.port.out.EvenementInstitutionCharge;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase.EnvoyerNotificationCommande;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import com.yowyob.teachingeducation.shared.evenement.AbonneEvenement;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Notifie les administrateurs de la plateforme (CU03 étape 4 : nouveau dossier à vérifier) et
 * les administrateurs de l'institution lors des décisions (CU04, CU05).
 */
@Component
class NotifierActeursInstitution implements AbonneEvenement {

    private static final Set<String> TYPES = Set.of(
            "institutions.institution.soumise",
            "institutions.institution.verifiee",
            "institutions.institution.refusee",
            "institutions.institution.suspendue",
            "institutions.institution.retablie",
            "institutions.institution.revoquee");

    private final InstitutionRepositoryPort depot;
    private final GererAutorisationsUseCase autorisations;
    private final NotifierUseCase notifications;

    NotifierActeursInstitution(
            InstitutionRepositoryPort depot,
            GererAutorisationsUseCase autorisations,
            NotifierUseCase notifications) {
        this.depot = depot;
        this.autorisations = autorisations;
        this.notifications = notifications;
    }

    @Override
    public String nom() {
        return "institutions.notifications";
    }

    @Override
    public Set<String> types() {
        return TYPES;
    }

    @Override
    public Mono<Void> traiter(EvenementRecu evenement) {
        EvenementInstitutionCharge charge = evenement.charge(EvenementInstitutionCharge.class);
        UUID institutionId = charge.institutionId() != null ? charge.institutionId() : evenement.institutionId();
        if (institutionId == null) {
            return Mono.empty();
        }
        return depot.trouver(institutionId).flatMap(inst -> switch (evenement.type()) {
            case "institutions.institution.soumise" -> autorisations
                    .utilisateursPlateforme(RolePlateforme.ADMINISTRATEUR)
                    .concatMap(adminId -> notifications.envoyer(new EnvoyerNotificationCommande(
                            adminId,
                            null,
                            ModeleNotification.INSTITUTION_A_VERIFIER,
                            "Nouveau dossier d'institution à vérifier",
                            "L'institution " + inst.nom() + " (" + inst.code() + ") a soumis son dossier.",
                            Map.of("institutionId", inst.id().toString(), "code", inst.code()))))
                    .then();
            case "institutions.institution.verifiee" -> notifierAdminsInstitution(
                    inst.id(),
                    ModeleNotification.INSTITUTION_VERIFIEE,
                    "Institution vérifiée",
                    "Votre institution " + inst.nom() + " est désormais vérifiée.",
                    Map.of("institutionId", inst.id().toString(), "code", inst.code()));
            case "institutions.institution.refusee" -> notifierAdminsInstitution(
                    inst.id(),
                    ModeleNotification.INSTITUTION_REFUSEE,
                    "Dossier d'institution refusé",
                    "Le dossier de " + inst.nom() + " a été refusé : " + nonNull(charge.motif()),
                    Map.of("institutionId", inst.id().toString(), "motif", nonNull(charge.motif())));
            case "institutions.institution.suspendue" -> notifierAdminsInstitution(
                    inst.id(),
                    ModeleNotification.INSTITUTION_SUSPENDUE,
                    "Institution suspendue",
                    "Votre institution " + inst.nom() + " a été suspendue : " + nonNull(charge.motif()),
                    Map.of("institutionId", inst.id().toString(), "motif", nonNull(charge.motif())));
            case "institutions.institution.retablie" -> notifierAdminsInstitution(
                    inst.id(),
                    ModeleNotification.INSTITUTION_RETABLIE,
                    "Institution rétablie",
                    "Votre institution " + inst.nom() + " a été rétablie.",
                    Map.of("institutionId", inst.id().toString()));
            case "institutions.institution.revoquee" -> notifierAdminsInstitution(
                    inst.id(),
                    ModeleNotification.INSTITUTION_REVOQUEE,
                    "Institution révoquée",
                    "Votre institution " + inst.nom() + " a été révoquée définitivement : " + nonNull(charge.motif()),
                    Map.of("institutionId", inst.id().toString(), "motif", nonNull(charge.motif())));
            default -> Mono.empty();
        });
    }

    private Mono<Void> notifierAdminsInstitution(
            UUID institutionId,
            ModeleNotification modele,
            String titre,
            String corps,
            Map<String, String> variables) {
        return autorisations.utilisateursAyant(institutionId, RoleCampus.ADMINISTRATEUR)
                .concatMap(adminId -> notifications.envoyer(new EnvoyerNotificationCommande(
                        adminId, institutionId, modele, titre, corps, variables)))
                .then();
    }

    private static String nonNull(String texte) {
        return texte == null ? "" : texte;
    }
}
