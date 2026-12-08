package com.yowyob.teachingeducation.campus.application.service;

import com.yowyob.teachingeducation.campus.application.port.in.GererInscriptionsUseCase;
import com.yowyob.teachingeducation.campus.application.port.out.InscriptionRepositoryPort;
import com.yowyob.teachingeducation.campus.application.port.out.ProgrammeRepositoryPort;
import com.yowyob.teachingeducation.campus.domain.EtatInscription;
import com.yowyob.teachingeducation.campus.domain.Inscription;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class InscriptionService implements GererInscriptionsUseCase {

    private final ContexteRequete contexte;
    private final InscriptionRepositoryPort inscriptions;
    private final ProgrammeRepositoryPort programmes;

    public InscriptionService(
            ContexteRequete contexte, InscriptionRepositoryPort inscriptions, ProgrammeRepositoryPort programmes) {
        this.contexte = contexte;
        this.inscriptions = inscriptions;
        this.programmes = programmes;
    }

    @Override
    public Mono<Inscription> inscrire(InscrireEtudiantCommande commande) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> programmes.trouver(commande.programmeId(), ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Programme introuvable.")))
                        .flatMap(p -> inscriptions.existeInscription(ctx.institutionId(), commande.etudiantId(), p.id())
                                .flatMap(existe -> existe
                                        ? Mono.error(new Erreurs.Conflit("INSCRIPTION_EXISTANTE", "Cet étudiant est déjà inscrit à ce programme."))
                                        : inscriptions.enregistrer(Inscription.nouvelle(ctx.institutionId(), commande.etudiantId(), p.id())))));
    }

    @Override
    public Mono<PageReponse<Inscription>> listerParProgramme(UUID programmeId, PageDemandee page) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR)
                .flatMap(ctx -> programmes.trouver(programmeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Programme introuvable.")))
                        .flatMap(p -> PageReponse.de(
                                inscriptions.pageParProgramme(ctx.institutionId(), p.id(), page),
                                inscriptions.compterParProgramme(ctx.institutionId(), p.id()),
                                page)));
    }

    @Override
    public Mono<Inscription> changerEtat(UUID inscriptionId, EtatInscription nouvelEtat) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> inscriptions.trouver(inscriptionId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Inscription introuvable.")))
                        .flatMap(ins -> inscriptions.mettreAJour(ins.changerEtat(nouvelEtat))));
    }
}
