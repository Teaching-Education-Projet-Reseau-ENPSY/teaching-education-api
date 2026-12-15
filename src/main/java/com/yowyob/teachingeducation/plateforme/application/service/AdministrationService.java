package com.yowyob.teachingeducation.plateforme.application.service;

import com.yowyob.teachingeducation.plateforme.PlateformeProperties;
import com.yowyob.teachingeducation.plateforme.application.port.in.AdministrerPlateformeUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.in.JournaliserUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.in.LireParametresCommerciauxUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.out.JournalRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.NotificationRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.ParametreRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.SessionsKernelPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.SuspensionRepositoryPort;
import com.yowyob.teachingeducation.plateforme.domain.ActionJournal;
import com.yowyob.teachingeducation.plateforme.domain.CleParametre;
import com.yowyob.teachingeducation.plateforme.domain.FiltreJournal;
import com.yowyob.teachingeducation.plateforme.domain.NotificationMetier;
import com.yowyob.teachingeducation.plateforme.domain.ParametrePlateforme;
import com.yowyob.teachingeducation.plateforme.domain.Suspension;
import com.yowyob.teachingeducation.shared.securite.ConsultationSuspensionsPort;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class AdministrationService
        implements AdministrerPlateformeUseCase, JournaliserUseCase, LireParametresCommerciauxUseCase {

    private final ContexteRequete contexte;
    private final SuspensionRepositoryPort suspensions;
    private final ParametreRepositoryPort parametres;
    private final JournalRepositoryPort journal;
    private final NotificationRepositoryPort notifications;
    private final SessionsKernelPort sessions;
    private final ConsultationSuspensionsPort cacheSuspensions;
    private final PlateformeProperties defauts;

    public AdministrationService(ContexteRequete contexte, SuspensionRepositoryPort suspensions,
            ParametreRepositoryPort parametres, JournalRepositoryPort journal,
            NotificationRepositoryPort notifications, SessionsKernelPort sessions,
            ConsultationSuspensionsPort cacheSuspensions, PlateformeProperties defauts) {
        this.contexte = contexte;
        this.suspensions = suspensions;
        this.parametres = parametres;
        this.journal = journal;
        this.notifications = notifications;
        this.sessions = sessions;
        this.cacheSuspensions = cacheSuspensions;
        this.defauts = defauts;
    }

    @Override
    public Mono<Suspension> suspendre(String utilisateurId, String motif, String adresseIp) {
        if (motif == null || motif.isBlank()) {
            return Mono.error(new Erreurs.RequeteInvalide("SUSPENSION_INVALIDE", "Le motif de suspension est obligatoire."));
        }
        return contexte.administrateurPlateforme().flatMap(admin -> suspensions.activeDe(utilisateurId)
                .flatMap(existante -> Mono.<Suspension>error(
                        new Erreurs.Conflit("DEJA_SUSPENDU", "Cet utilisateur est déjà suspendu.")))
                .switchIfEmpty(Mono.defer(() -> {
                    try {
                        Suspension s = Suspension.nouvelle(utilisateurId, motif, admin.id());
                        return suspensions.enregistrer(s)
                                .flatMap(enregistree -> {
                                    cacheSuspensions.invalider(utilisateurId);
                                    return sessions.revoquerSessions(utilisateurId)
                                            .onErrorResume(e -> journaliser(admin.id(), "REVOCATION_SESSIONS_ECHEC",
                                                    utilisateurId, e.getMessage(), adresseIp).then())
                                            .then(journaliser(admin.id(), "SUSPENSION", utilisateurId, motif, adresseIp))
                                            .thenReturn(enregistree);
                                });
                    } catch (IllegalArgumentException e) {
                        return Mono.error(new Erreurs.RequeteInvalide("SUSPENSION_INVALIDE", e.getMessage()));
                    }
                })));
    }

    @Override
    public Mono<Suspension> leverSuspension(UUID suspensionId, String adresseIp) {
        return contexte.administrateurPlateforme().flatMap(admin -> suspensions.trouver(suspensionId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Suspension introuvable.")))
                .flatMap(s -> {
                    if (!s.estActive()) {
                        return Mono.error(new Erreurs.Conflit("SUSPENSION_INACTIVE", "Cette suspension est déjà levée."));
                    }
                    return suspensions.enregistrer(s.lever()).flatMap(levee -> {
                        cacheSuspensions.invalider(s.utilisateurId());
                        return journaliser(admin.id(), "LEVEE_SUSPENSION", s.utilisateurId(), s.id().toString(),
                                adresseIp).thenReturn(levee);
                    });
                }));
    }

    @Override
    public Mono<PageReponse<Suspension>> listerSuspensions(PageDemandee page, boolean activesSeulement) {
        return contexte.administrateurPlateforme()
                .flatMap(admin -> PageReponse.de(suspensions.page(activesSeulement, page),
                        suspensions.compter(activesSeulement), page));
    }

    @Override
    public Mono<ParametrePlateforme> enregistrerParametre(CleParametre cle, String valeur, Instant effetLe,
            String adresseIp) {
        return contexte.administrateurPlateforme().flatMap(admin -> {
            if (effetLe != null && effetLe.isBefore(Instant.now())) {
                return Mono.error(new Erreurs.RequeteInvalide("PARAMETRE_INVALIDE",
                        "La date d'effet ne peut pas être antérieure à maintenant."));
            }
            try {
                ParametrePlateforme p = ParametrePlateforme.de(cle, valeur, effetLe, admin.id());
                return parametres.enregistrer(p)
                        .flatMap(enregistree -> journaliser(admin.id(), "PARAMETRE", cle.name(), valeur, adresseIp)
                                .thenReturn(enregistree));
            } catch (IllegalArgumentException e) {
                return Mono.error(new Erreurs.RequeteInvalide("PARAMETRE_INVALIDE", e.getMessage()));
            }
        });
    }

    @Override
    public Mono<PageReponse<ParametrePlateforme>> listerParametres(PageDemandee page) {
        return contexte.administrateurPlateforme()
                .flatMap(admin -> PageReponse.de(parametres.page(page), parametres.compter(), page));
    }

    @Override
    public Mono<PageReponse<ActionJournal>> journal(FiltreJournal filtre, PageDemandee page) {
        return contexte.administrateurPlateforme()
                .flatMap(admin -> PageReponse.de(journal.page(filtre, page), journal.compter(filtre), page));
    }

    @Override
    public Mono<PageReponse<NotificationMetier>> notificationsEnEchec(PageDemandee page) {
        return contexte.administrateurPlateforme()
                .flatMap(admin -> PageReponse.de(notifications.echecs(page), notifications.compterEchecs(), page));
    }

    @Override
    public Mono<ActionJournal> journaliser(String acteurId, String action, String cibleId, String detail,
            String adresseIp) {
        return journal.enregistrer(ActionJournal.de(acteurId, action, cibleId, detail, adresseIp));
    }

    @Override
    public Mono<BigDecimal> commissionPourcent(Instant a) {
        return parametres.enVigueur(CleParametre.COMMISSION_POURCENT, a)
                .map(p -> new BigDecimal(p.valeur()))
                .defaultIfEmpty(defauts.commissionPourcentDefaut());
    }

    @Override
    public Mono<Long> seuilVersementXaf(Instant a) {
        return parametres.enVigueur(CleParametre.SEUIL_VERSEMENT_XAF, a)
                .map(p -> Long.parseLong(p.valeur()))
                .defaultIfEmpty(defauts.seuilVersementXafDefaut());
    }

    @Override
    public Mono<ParametrePlateforme> commission(Instant a) {
        return parametres.enVigueur(CleParametre.COMMISSION_POURCENT, a);
    }

    @Override
    public Mono<ParametrePlateforme> seuilVersement(Instant a) {
        return parametres.enVigueur(CleParametre.SEUIL_VERSEMENT_XAF, a);
    }
}
