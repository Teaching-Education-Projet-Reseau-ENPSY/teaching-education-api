package com.yowyob.teachingeducation.plateforme.application.service;

import com.yowyob.teachingeducation.plateforme.application.port.in.AccesSupportActifPort;
import com.yowyob.teachingeducation.plateforme.application.port.in.GererAccesSupportUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.in.JournaliserUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase.EnvoyerNotificationCommande;
import com.yowyob.teachingeducation.plateforme.application.port.out.AccesSupportRepositoryPort;
import com.yowyob.teachingeducation.plateforme.domain.AccesSupport;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.securite.UtilisateurCourant;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class AccesSupportService implements GererAccesSupportUseCase, AccesSupportActifPort {

    private final ContexteRequete contexte;
    private final AccesSupportRepositoryPort acces;
    private final JournaliserUseCase journal;
    private final NotifierUseCase notifications;
    private final GererAutorisationsUseCase autorisations;

    public AccesSupportService(ContexteRequete contexte, AccesSupportRepositoryPort acces, JournaliserUseCase journal,
            NotifierUseCase notifications, GererAutorisationsUseCase autorisations) {
        this.contexte = contexte;
        this.acces = acces;
        this.journal = journal;
        this.notifications = notifications;
        this.autorisations = autorisations;
    }

    @Override
    public Mono<AccesSupport> demander(UUID institutionId, String motif, boolean notesAutorisees,
            boolean copiesAutorisees, String adresseIp) {
        return contexte.administrateurPlateforme().flatMap(admin -> {
            AccesSupport demande = AccesSupport.demander(institutionId, motif, admin.id(), notesAutorisees,
                    copiesAutorisees);
            return acces.enregistrer(demande)
                    .flatMap(d -> journal.journaliser(admin.id(), "SUPPORT_DEMANDE", institutionId.toString(), motif,
                            adresseIp).thenReturn(d))
                    .flatMap(d -> prevenirAdministrateurs(d).thenReturn(d));
        });
    }

    @Override
    public Mono<AccesSupport> accepter(UUID accesId, String adresseIp) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR).flatMap(ctx -> charger(accesId, ctx.institutionId())
                .flatMap(a -> {
                    if (a.etat() != AccesSupport.Etat.DEMANDE) {
                        return Mono.error(new Erreurs.Conflit("SUPPORT_DEJA_DECIDE", "Cette demande a déjà été tranchée."));
                    }
                    return acces.enregistrer(a.accepter(ctx.utilisateurId()))
                            .flatMap(ok -> journal.journaliser(ctx.utilisateurId(), "SUPPORT_ACCEPTE",
                                    accesId.toString(), a.motif(), adresseIp).thenReturn(ok));
                }));
    }

    @Override
    public Mono<AccesSupport> refuser(UUID accesId, String adresseIp) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR).flatMap(ctx -> charger(accesId, ctx.institutionId())
                .flatMap(a -> {
                    if (a.etat() != AccesSupport.Etat.DEMANDE) {
                        return Mono.error(new Erreurs.Conflit("SUPPORT_DEJA_DECIDE", "Cette demande a déjà été tranchée."));
                    }
                    return acces.enregistrer(a.refuser(ctx.utilisateurId()))
                            .flatMap(ok -> journal.journaliser(ctx.utilisateurId(), "SUPPORT_REFUSE",
                                    accesId.toString(), a.motif(), adresseIp).thenReturn(ok));
                }));
    }

    @Override
    public Mono<AccesSupport> fermer(UUID accesId, String adresseIp) {
        return acces.trouver(accesId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Demande de support introuvable.")))
                .flatMap(a -> autoriserFermeture(a).flatMap(acteur -> {
                    if (a.etat() != AccesSupport.Etat.ACCEPTE) {
                        return Mono.error(new Erreurs.Conflit("SUPPORT_NON_ACTIF",
                                "Seul un accès accepté peut être fermé."));
                    }
                    return acces.enregistrer(a.fermer())
                            .flatMap(ok -> journal.journaliser(acteur, "SUPPORT_FERME", accesId.toString(), a.motif(),
                                    adresseIp).thenReturn(ok));
                }));
    }

    @Override
    public Mono<PageReponse<AccesSupport>> lister(PageDemandee page) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> PageReponse.de(acces.pageInstitution(ctx.institutionId(), page),
                        acces.compterInstitution(ctx.institutionId()), page));
    }

    @Override
    public Mono<PageReponse<AccesSupport>> listerMesDemandes(PageDemandee page) {
        return contexte.administrateurPlateforme()
                .flatMap(admin -> PageReponse.de(acces.pageDemandeur(admin.id(), page),
                        acces.compterDemandeur(admin.id()), page));
    }

    @Override
    public Mono<Void> expirerEchus() {
        return acces.expires(Instant.now()).concatMap(a -> acces.enregistrer(a.expirer())
                .flatMap(e -> journal.journaliser("systeme", "SUPPORT_EXPIRE", a.id().toString(),
                        a.institutionId().toString(), null))).then();
    }

    @Override
    public Mono<AccesSupport> actif(UUID institutionId) {
        if (institutionId == null) {
            return Mono.empty();
        }
        return acces.actif(institutionId, Instant.now()).filter(a -> a.estActif(Instant.now()));
    }

    private Mono<AccesSupport> charger(UUID id, UUID institutionId) {
        return acces.trouver(id)
                .filter(a -> a.institutionId().equals(institutionId))
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Demande de support introuvable.")));
    }

    private Mono<String> autoriserFermeture(AccesSupport a) {
        return contexte.utilisateur().flatMap(moi -> {
            if (moi.id().equals(a.demandeurId())) {
                return contexte.administrateurPlateforme().map(UtilisateurCourant::id);
            }
            return contexte.institution(RoleCampus.ADMINISTRATEUR)
                    .filter(ctx -> ctx.institutionId().equals(a.institutionId()))
                    .map(ctx -> ctx.utilisateurId())
                    .switchIfEmpty(Mono.error(Erreurs.AccesRefuse::new));
        });
    }

    private Mono<Void> prevenirAdministrateurs(AccesSupport demande) {
        return autorisations.utilisateursAyant(demande.institutionId(), RoleCampus.ADMINISTRATEUR)
                .concatMap(adminId -> notifications.envoyer(new EnvoyerNotificationCommande(adminId,
                        demande.institutionId(), ModeleNotification.SUPPORT_PLATEFORME,
                        "Demande d'accès support", demande.motif(), null))
                        .onErrorResume(e -> Mono.empty()))
                .then();
    }
}
