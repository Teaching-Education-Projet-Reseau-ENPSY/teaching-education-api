package com.yowyob.teachingeducation.plateforme.application.service;

import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.plateforme.application.port.in.GererFichiersUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.out.FichierRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.MetadonneesFichier;
import com.yowyob.teachingeducation.plateforme.application.port.out.StockageFichiersPort;
import com.yowyob.teachingeducation.plateforme.domain.Fichier;
import com.yowyob.teachingeducation.plateforme.domain.LienSigne;
import com.yowyob.teachingeducation.plateforme.domain.UsageFichier;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteInstitution;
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
                .flatMap(ctx -> contexte.appelKernel()
                        .flatMap(appel -> rattacherApresKernel(commande, ctx.institutionId(), ctx.utilisateurId(),
                                appel)));
    }

    @Override
    public Mono<Fichier> rattacherPublic(RattacherFichierCommande commande) {
        if (commande.usage() != UsageFichier.CONTENU && commande.usage() != UsageFichier.AVATAR
                && commande.usage() != UsageFichier.JUSTIFICATIF) {
            return Mono.error(new Erreurs.RequeteInvalide("USAGE_PUBLIC_INTERDIT",
                    "Un fichier sans institution n'accepte que les usages CONTENU, AVATAR et JUSTIFICATIF."));
        }
        return contexte.utilisateur().flatMap(moi -> contexte.appelKernel()
                .flatMap(appel -> rattacherApresKernel(commande, null, moi.id(), appel)));
    }

    @Override
    public Mono<Fichier> verifierEtRattacherPieceInstitution(String kernelFileId, UUID institutionId) {
        if (kernelFileId == null || kernelFileId.isBlank() || institutionId == null) {
            return Mono.error(new Erreurs.RequeteInvalide("PIECE_INSTITUTION_INVALIDE",
                    "La référence du fichier et l'institution sont obligatoires."));
        }
        return contexte.utilisateur().flatMap(moi -> fichiers.trouverParKernelFileId(kernelFileId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Pièce justificative introuvable.")))
                .flatMap(fichier -> {
                    if (!fichier.estProprietaire(moi.id())) {
                        return Mono.error(new Erreurs.AccesRefuse(
                                "La pièce justificative n'appartient pas à l'utilisateur connecté."));
                    }
                    if (fichier.usage() != UsageFichier.JUSTIFICATIF) {
                        return Mono.error(new Erreurs.RequeteInvalide("USAGE_FICHIER_INVALIDE",
                                "Le fichier doit avoir l'usage JUSTIFICATIF."));
                    }
                    if (fichier.institutionId() != null && !fichier.institutionId().equals(institutionId)) {
                        return Mono.error(new Erreurs.RessourceIntrouvable("Pièce justificative introuvable."));
                    }
                    return fichier.institutionId() != null
                            ? Mono.just(fichier)
                            : fichiers.rattacherInstitution(fichier.rattacherA(institutionId));
                }));
    }

    private Mono<Fichier> rattacherApresKernel(RattacherFichierCommande commande, UUID institutionId,
            String proprietaireId, KernelAppel appel) {
        return fichiers.trouverParKernelFileId(commande.kernelFileId())
                .flatMap(existant -> Mono.<Fichier>error(
                        new Erreurs.Conflit("FICHIER_DEJA_RATTACHE", "Ce fichier Kernel est déjà rattaché.")))
                .switchIfEmpty(stockage.metadonnees(commande.kernelFileId(), appel)
                        .onErrorMap(e -> new Erreurs.RequeteInvalide("FICHIER_KERNEL_INTROUVABLE",
                                "Le fichier n'existe pas auprès du core FILE."))
                        .flatMap(meta -> validerMeta(meta, proprietaireId, appel)
                                .then(Mono.defer(() -> creer(commande, institutionId, proprietaireId, meta)))));
    }

    private Mono<Void> validerMeta(MetadonneesFichier meta, String proprietaireId, KernelAppel appel) {
        if (meta.id() == null) {
            return Mono.error(new Erreurs.RequeteInvalide("FICHIER_KERNEL_INTROUVABLE",
                    "Le fichier n'existe pas auprès du core FILE."));
        }
        if (meta.proprietaireId() != null && !meta.proprietaireId().equals(proprietaireId)) {
            return Mono.error(new Erreurs.AccesRefuse("Ce fichier Kernel n'appartient pas à l'utilisateur connecté."));
        }
        // FILE n'expose plus de tenantId : l'isolation se fait sur organizationId, comparé à
        // l'organisation Kernel de la session lorsque les deux sont connus.
        if (meta.organizationId() != null && appel != null && appel.organisationId() != null
                && !meta.organizationId().equals(appel.organisationId())) {
            return Mono.error(new Erreurs.AccesRefuse("Ce fichier n'appartient pas à cette organisation."));
        }
        return Mono.empty();
    }

    private Mono<Fichier> creer(RattacherFichierCommande commande, UUID institutionId, String proprietaireId,
            MetadonneesFichier meta) {
        String mime = meta.typeMime() != null ? meta.typeMime() : commande.typeMime();
        long taille = meta.tailleOctets() > 0 ? meta.tailleOctets() : commande.tailleOctets();
        try {
            Fichier fichier = Fichier.nouveau(commande.kernelFileId(), institutionId, proprietaireId, commande.usage(),
                    commande.nom(), mime, taille);
            return fichiers.enregistrer(fichier);
        } catch (IllegalArgumentException e) {
            return Mono.error(new Erreurs.RequeteInvalide("FICHIER_INVALIDE", e.getMessage()));
        }
    }

    @Override
    public Mono<PageReponse<Fichier>> lister(PageDemandee page) {
        return contexte.institution().flatMap(ctx -> {
            String filtreProprio = ctx.a(RoleCampus.ADMINISTRATEUR) ? null : ctx.utilisateurId();
            return PageReponse.de(fichiers.page(ctx.institutionId(), filtreProprio, page),
                    fichiers.compter(ctx.institutionId(), filtreProprio), page);
        });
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
                .flatMap(ctx -> fichiers.trouver(fichierId, ctx.institutionId())
                        .filter(f -> peutLire(ctx, f))
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Fichier introuvable."))));
    }

    @Override
    public Mono<LienSigne> ouvrir(UUID fichierId, Duration duree) {
        return consulter(fichierId).flatMap(fichier -> contexte.appelKernel()
                .flatMap(appel -> signer(fichier, duree, appel)));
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

    @Override
    public Mono<Fichier> trouverApresControle(UUID fichierId, UUID institutionId) {
        return (institutionId == null ? fichiers.trouverPublic(fichierId) : fichiers.trouver(fichierId, institutionId))
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Fichier introuvable.")));
    }

    private static boolean peutLire(ContexteInstitution ctx, Fichier fichier) {
        return ctx.a(RoleCampus.ADMINISTRATEUR) || fichier.estProprietaire(ctx.utilisateurId());
    }

    private Mono<LienSigne> signer(Fichier fichier, Duration duree, KernelAppel appel) {
        Duration retenue = duree == null || duree.compareTo(LienSigne.DUREE_MAX) > 0 ? LienSigne.DUREE_MAX : duree;
        return stockage.lienSigne(fichier.kernelFileId(), retenue, appel)
                .map(url -> LienSigne.de(fichier.id(), url, retenue));
    }
}
