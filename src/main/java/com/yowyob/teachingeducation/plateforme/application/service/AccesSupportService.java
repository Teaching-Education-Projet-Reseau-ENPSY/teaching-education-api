package com.yowyob.teachingeducation.plateforme.application.service;

import com.yowyob.teachingeducation.plateforme.application.port.in.GererAccesSupportUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.in.JournaliserUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.out.AccesSupportRepositoryPort;
import com.yowyob.teachingeducation.plateforme.domain.AccesSupport;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class AccesSupportService implements GererAccesSupportUseCase {

    private final ContexteRequete contexte;
    private final AccesSupportRepositoryPort acces;
    private final JournaliserUseCase journal;

    public AccesSupportService(ContexteRequete contexte, AccesSupportRepositoryPort acces, JournaliserUseCase journal) {
        this.contexte = contexte;
        this.acces = acces;
        this.journal = journal;
    }

    @Override
    public Mono<AccesSupport> demander(UUID institutionId, String motif, boolean notesAutorisees,
            boolean copiesAutorisees, String adresseIp) {
        return contexte.administrateurPlateforme().flatMap(admin -> {
            AccesSupport demande = AccesSupport.demander(institutionId, motif, admin.id(), notesAutorisees,
                    copiesAutorisees);
            return acces.enregistrer(demande)
                    .flatMap(d -> journal.journaliser(admin.id(), "SUPPORT_DEMANDE", institutionId.toString(), motif,
                            adresseIp).thenReturn(d));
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
    public Mono<PageReponse<AccesSupport>> lister(PageDemandee page) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> PageReponse.de(acces.pageInstitution(ctx.institutionId(), page),
                        acces.compterInstitution(ctx.institutionId()), page));
    }

    @Override
    public Mono<Void> expirerEchus() {
        return acces.expires(Instant.now()).concatMap(a -> acces.enregistrer(a.expirer())).then();
    }

    private Mono<AccesSupport> charger(UUID id, UUID institutionId) {
        return acces.trouver(id)
                .filter(a -> a.institutionId().equals(institutionId))
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Demande de support introuvable.")));
    }
}
