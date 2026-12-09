package com.yowyob.teachingeducation.plateforme.application.service;

import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.plateforme.application.port.in.GererFichiersUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.out.FichierRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.StockageFichiersPort;
import com.yowyob.teachingeducation.plateforme.domain.Fichier;
import com.yowyob.teachingeducation.plateforme.domain.LienSigne;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.time.Duration;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class FichierService implements GererFichiersUseCase {

    private final ContexteRequete contexte;
    private final FichierRepositoryPort fichiers;
    private final StockageFichiersPort stockage;

    public FichierService(ContexteRequete contexte, FichierRepositoryPort fichiers, StockageFichiersPort stockage) {
        this.contexte = contexte;
        this.fichiers = fichiers;
        this.stockage = stockage;
    }

    @Override
    public Mono<Fichier> rattacher(RattacherFichierCommande commande) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> creer(commande, ctx.institutionId(), ctx.utilisateurId()));
    }

    @Override
    public Mono<Fichier> rattacherPublic(RattacherFichierCommande commande) {
        return contexte.utilisateur().flatMap(moi -> creer(commande, null, moi.id()));
    }

    private Mono<Fichier> creer(RattacherFichierCommande commande, UUID institutionId, String proprietaireId) {
        try {
            Fichier fichier = Fichier.nouveau(commande.kernelFileId(), institutionId, proprietaireId, commande.usage(),
                    commande.nom(), commande.typeMime(), commande.tailleOctets());
            return fichiers.enregistrer(fichier);
        } catch (IllegalArgumentException e) {
            return Mono.error(new Erreurs.RequeteInvalide("FICHIER_INVALIDE", e.getMessage()));
        }
    }

    @Override
    public Mono<PageReponse<Fichier>> lister(PageDemandee page) {
        return contexte.institution()
                .flatMap(ctx -> PageReponse.de(fichiers.page(ctx.institutionId(), page),
                        fichiers.compter(ctx.institutionId()), page));
    }

    @Override
    public Mono<PageReponse<Fichier>> listerPublics(PageDemandee page) {
        return contexte.utilisateur()
                .flatMap(moi -> PageReponse.de(fichiers.pagePublics(moi.id(), page), fichiers.compterPublics(moi.id()),
                        page));
    }

    @Override
    public Mono<Fichier> consulter(UUID fichierId) {
        return contexte.institution()
                .flatMap(ctx -> fichiers.trouver(fichierId, ctx.institutionId()))
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Fichier introuvable.")));
    }

    @Override
    public Mono<LienSigne> ouvrir(UUID fichierId, Duration duree) {
        return contexte.institution().flatMap(ctx -> fichiers.trouver(fichierId, ctx.institutionId())
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Fichier introuvable.")))
                .flatMap(fichier -> contexte.appelKernel()
                        .flatMap(appel -> signer(fichier, duree, appel))));
    }

    @Override
    public Mono<LienSigne> ouvrirApresControle(UUID fichierId, UUID institutionId, Duration duree) {
        return fichiers.trouver(fichierId, institutionId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Fichier introuvable.")))
                .flatMap(fichier -> signer(fichier, duree, KernelAppel.application()));
    }

    @Override
    public Mono<LienSigne> ouvrirPublicApresControle(UUID fichierId, Duration duree) {
        return fichiers.trouverPublic(fichierId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Fichier introuvable.")))
                .flatMap(fichier -> signer(fichier, duree, KernelAppel.application()));
    }

    private Mono<LienSigne> signer(Fichier fichier, Duration duree, KernelAppel appel) {
        Duration retenue = duree == null || duree.compareTo(LienSigne.DUREE_MAX) > 0 ? LienSigne.DUREE_MAX : duree;
        return stockage.lienSigne(fichier.kernelFileId(), retenue, appel)
                .map(url -> LienSigne.de(fichier.id(), url, retenue));
    }
}
