package com.yowyob.teachingeducation.plateforme.application.service;

import com.yowyob.teachingeducation.plateforme.application.port.in.AdministrerPlateformeUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.out.JournalRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.ParametreRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.SuspensionRepositoryPort;
import com.yowyob.teachingeducation.plateforme.domain.ActionJournal;
import com.yowyob.teachingeducation.plateforme.domain.ParametrePlateforme;
import com.yowyob.teachingeducation.plateforme.domain.Suspension;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class AdministrationService implements AdministrerPlateformeUseCase {

    private final ContexteRequete contexte;
    private final SuspensionRepositoryPort suspensions;
    private final ParametreRepositoryPort parametres;
    private final JournalRepositoryPort journal;

    public AdministrationService(ContexteRequete contexte, SuspensionRepositoryPort suspensions,
            ParametreRepositoryPort parametres, JournalRepositoryPort journal) {
        this.contexte = contexte;
        this.suspensions = suspensions;
        this.parametres = parametres;
        this.journal = journal;
    }

    @Override
    public Mono<Suspension> suspendre(String utilisateurId, String motif) {
        return contexte.administrateurPlateforme().flatMap(admin -> suspensions.activeDe(utilisateurId)
                .flatMap(existante -> Mono.<Suspension>error(
                        new Erreurs.Conflit("DEJA_SUSPENDU", "Cet utilisateur est déjà suspendu.")))
                .switchIfEmpty(Mono.defer(() -> {
                    try {
                        Suspension s = Suspension.nouvelle(utilisateurId, motif, admin.id());
                        return suspensions.enregistrer(s)
                                .flatMap(enregistree -> journal.enregistrer(
                                                ActionJournal.de(admin.id(), "SUSPENSION", utilisateurId, motif))
                                        .thenReturn(enregistree));
                    } catch (IllegalArgumentException e) {
                        return Mono.error(new Erreurs.RequeteInvalide("SUSPENSION_INVALIDE", e.getMessage()));
                    }
                })));
    }

    @Override
    public Mono<Suspension> leverSuspension(UUID suspensionId) {
        return contexte.administrateurPlateforme().flatMap(admin -> suspensions.trouver(suspensionId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Suspension introuvable.")))
                .flatMap(s -> {
                    if (!s.estActive()) {
                        return Mono.error(new Erreurs.Conflit("SUSPENSION_INACTIVE", "Cette suspension est déjà levée."));
                    }
                    return suspensions.enregistrer(s.lever())
                            .flatMap(levee -> journal.enregistrer(
                                            ActionJournal.de(admin.id(), "LEVEE_SUSPENSION", s.utilisateurId(), s.id().toString()))
                                    .thenReturn(levee));
                }));
    }

    @Override
    public Mono<PageReponse<Suspension>> listerSuspensions(PageDemandee page, boolean activesSeulement) {
        return contexte.administrateurPlateforme()
                .flatMap(admin -> PageReponse.de(suspensions.page(activesSeulement, page),
                        suspensions.compter(activesSeulement), page));
    }

    @Override
    public Mono<ParametrePlateforme> enregistrerParametre(String cle, String valeur) {
        return contexte.administrateurPlateforme().flatMap(admin -> {
            try {
                ParametrePlateforme p = ParametrePlateforme.de(cle, valeur);
                return parametres.enregistrer(p)
                        .flatMap(enregistree -> journal.enregistrer(
                                ActionJournal.de(admin.id(), "PARAMETRE", cle, valeur)).thenReturn(enregistree));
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
    public Mono<PageReponse<ActionJournal>> journal(PageDemandee page) {
        return contexte.administrateurPlateforme()
                .flatMap(admin -> PageReponse.de(journal.page(page), journal.compter(), page));
    }
}
