package com.yowyob.teachingeducation.institutions.adapter.in.evenement;

import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionRepositoryPort;
import com.yowyob.teachingeducation.institutions.application.port.out.KycKernelPort;
import com.yowyob.teachingeducation.institutions.application.port.out.OrganisationKernelPort;
import com.yowyob.teachingeducation.institutions.application.port.out.EvenementInstitutionCharge;
import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.kernel.KernelClientProperties;
import com.yowyob.teachingeducation.shared.evenement.AbonneEvenement;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Synchronise l'état de l'institution avec le Kernel Yowyob (ORGANIZATION et KYC) hors de la
 * transaction métier : notre base reste la source de vérité et le relais d'événements réessaie si
 * le Kernel est momentanément indisponible.
 */
@Component
class SynchroniserKernelInstitution implements AbonneEvenement {

    private static final Logger LOGGER = LoggerFactory.getLogger(SynchroniserKernelInstitution.class);

    private static final Set<String> TYPES = Set.of(
            "institutions.institution.soumise",
            "institutions.institution.verifiee",
            "institutions.institution.refusee",
            "institutions.institution.suspendue",
            "institutions.institution.retablie",
            "institutions.institution.revoquee");

    private final InstitutionRepositoryPort depot;
    private final OrganisationKernelPort organisations;
    private final KycKernelPort kyc;
    private final KernelClientProperties proprietes;
    private final ConcurrentHashMap<UUID, Mono<Institution>> creationsEnCours = new ConcurrentHashMap<>();

    SynchroniserKernelInstitution(
            InstitutionRepositoryPort depot,
            OrganisationKernelPort organisations,
            KycKernelPort kyc,
            KernelClientProperties proprietes) {
        this.depot = depot;
        this.organisations = organisations;
        this.kyc = kyc;
        this.proprietes = proprietes;
    }

    @Override
    public String nom() {
        return "institutions.synchronisation-kernel";
    }

    @Override
    public Set<String> types() {
        return TYPES;
    }

    @Override
    public Mono<Void> traiter(EvenementRecu evenement) {
        EvenementInstitutionCharge charge = evenement.charge(EvenementInstitutionCharge.class);
        UUID institutionId = charge.institutionId() != null ? charge.institutionId() : evenement.institutionId();
        if (institutionId == null || !proprietes.cleConfiguree()) {
            return Mono.empty();
        }
        return depot.trouver(institutionId).flatMap(institution -> switch (evenement.type()) {
            case "institutions.institution.soumise" -> synchroniserSoumission(institution);
            case "institutions.institution.verifiee" -> garantirOrganisation(institution)
                    .flatMap(inst -> organisations.approuver(inst.organisationKernelId()));
            case "institutions.institution.refusee" -> garantirOrganisation(institution)
                    .flatMap(inst -> organisations.refuser(inst.organisationKernelId(), charge.motif()));
            case "institutions.institution.suspendue" -> garantirOrganisation(institution)
                    .flatMap(inst -> organisations.suspendre(inst.organisationKernelId(), charge.motif()));
            case "institutions.institution.retablie" -> garantirOrganisation(institution)
                    .flatMap(inst -> organisations.retablir(inst.organisationKernelId()));
            case "institutions.institution.revoquee" -> garantirOrganisation(institution)
                    .flatMap(inst -> organisations.fermer(inst.organisationKernelId(), charge.motif()));
            default -> Mono.empty();
        });
    }

    private Mono<Void> synchroniserSoumission(Institution institution) {
        Mono<Void> verifierKyc = (institution.pieceIdentiteRepresentantRef() != null && !institution.kycVerifie())
                ? kyc.verifierIdentite(
                        institution.representantLegal(),
                        institution.pieceIdentiteRepresentantRef(),
                        KernelAppel.application())
                        .flatMap(verifie -> verifie ? depot.marquerKycVerifie(institution.id()) : Mono.empty())
                : Mono.empty();

        return verifierKyc.then(garantirOrganisation(institution)).then();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void resynchroniserAuDemarrage() {
        resynchroniserManquantes().subscribe(
                null,
                e -> LOGGER.warn("Resynchronisation Kernel des institutions en échec : {}", e.getMessage()));
    }

    /**
     * Resynchronise les institutions qui n'ont pas encore d'identifiant Kernel (par exemple créées
     * alors que {@code KERNEL_API_KEY} était absent).
     */
    public Mono<Void> resynchroniserManquantes() {
        if (!proprietes.cleConfiguree()) {
            return Mono.empty();
        }
        return depot.sansOrganisationKernel()
                .concatMap(institution -> synchroniserEtatCourant(institution)
                        .onErrorResume(e -> {
                            LOGGER.warn("Échec resynchronisation Kernel pour institution {} : {}",
                                    institution.id(), e.getMessage());
                            return Mono.empty();
                        }))
                .then();
    }

    private Mono<Void> synchroniserEtatCourant(Institution institution) {
        return switch (institution.etat()) {
            case EN_ATTENTE -> synchroniserSoumission(institution);
            case VERIFIEE -> garantirOrganisation(institution)
                    .flatMap(inst -> organisations.approuver(inst.organisationKernelId()));
            case REFUSEE -> garantirOrganisation(institution)
                    .flatMap(inst -> organisations.refuser(inst.organisationKernelId(), institution.motifDecision()));
            case SUSPENDUE -> garantirOrganisation(institution)
                    .flatMap(inst -> organisations.approuver(inst.organisationKernelId())
                            .then(organisations.suspendre(inst.organisationKernelId(), institution.motifDecision())));
            case REVOQUEE -> garantirOrganisation(institution)
                    .flatMap(inst -> organisations.approuver(inst.organisationKernelId())
                            .then(organisations.fermer(inst.organisationKernelId(), institution.revocationMotif())));
        };
    }

    private Mono<Institution> garantirOrganisation(Institution institution) {
        if (institution.organisationKernelId() != null && !institution.organisationKernelId().isBlank()) {
            return Mono.just(institution);
        }
        return creationsEnCours.computeIfAbsent(institution.id(), id ->
                depot.trouver(id)
                        .flatMap(actuelle -> {
                            if (actuelle.organisationKernelId() != null && !actuelle.organisationKernelId().isBlank()) {
                                return Mono.just(actuelle);
                            }
                            return organisations.creerOrganisation(actuelle, KernelAppel.application())
                                    .switchIfEmpty(Mono.error(new IllegalStateException(
                                            "Le Kernel n'a pas renvoyé l'identifiant de l'organisation créée.")))
                                    .flatMap(kernelId -> kernelId.isBlank()
                                            ? Mono.<Institution>error(new IllegalStateException(
                                                    "Le Kernel n'a pas renvoyé l'identifiant de l'organisation créée."))
                                            : depot.lierOrganisationKernelSiAbsente(actuelle.id(), kernelId)
                                                    .then(depot.trouver(actuelle.id())
                                                            .switchIfEmpty(Mono.error(new IllegalStateException(
                                                                    "L'institution a disparu après sa synchronisation Kernel.")))));
                        })
                        .doFinally(ignored -> creationsEnCours.remove(id))
                        .cache());
    }
}
