package com.yowyob.teachingeducation.catalogue.adapter.out.plateforme;

import com.yowyob.teachingeducation.catalogue.application.port.out.FichiersPort;
import com.yowyob.teachingeducation.plateforme.application.port.in.GererFichiersUseCase;
import com.yowyob.teachingeducation.plateforme.domain.LienSigne;
import com.yowyob.teachingeducation.plateforme.domain.UsageFichier;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Fichiers des unités par la façade du module plateforme (M9) : {@code trouverApresControle} au dépôt
 * (propriétaire, périmètre, usage) et {@code ouvrirPublicApresControle} pour l'aperçu public. Seuls
 * les fichiers rattachés comme publics sont ouvrables en aperçu ; l'auteur, l'administrateur du campus
 * et le modérateur ouvrent aussi les fichiers de campus du cours ({@link #lien}).
 */
@Component
class FichiersPlateforme implements FichiersPort {

    /** Usages admis pour le contenu d'une unité : CONTENU partout, RESSOURCE_CAMPUS dans un cours de campus. */
    private static final Set<UsageFichier> USAGES_PUBLICS = Set.of(UsageFichier.CONTENU);
    private static final Set<UsageFichier> USAGES_CAMPUS = Set.of(UsageFichier.CONTENU, UsageFichier.RESSOURCE_CAMPUS);

    private final GererFichiersUseCase fichiers;

    FichiersPlateforme(GererFichiersUseCase fichiers) {
        this.fichiers = fichiers;
    }

    @Override
    public Mono<Void> verifierDepot(UUID fichierId, String deposantId, UUID institutionId) {
        Set<UsageFichier> usages = institutionId == null ? USAGES_PUBLICS : USAGES_CAMPUS;
        return fichiers.trouverApresControle(fichierId, institutionId)
                .onErrorMap(Erreurs.RessourceIntrouvable.class,
                        e -> new FichierRefuse(institutionId == null
                                ? "Fichier introuvable : rattachez d'abord le fichier comme fichier public de contenu."
                                : "Fichier introuvable dans cette institution."))
                .flatMap(fichier -> {
                    if (!fichier.estProprietaire(deposantId)) {
                        return Mono.error(new FichierRefuse("Ce fichier ne vous appartient pas."));
                    }
                    if (!usages.contains(fichier.usage())) {
                        return Mono.error(new FichierRefuse("Ce fichier n'est pas un fichier de contenu de cours."));
                    }
                    return Mono.<Void>empty();
                });
    }

    @Override
    public Mono<Void> verifierJustificatif(UUID fichierId, String deposantId) {
        return fichiers.trouverApresControle(fichierId, null)
                .onErrorMap(Erreurs.RessourceIntrouvable.class, e -> new FichierRefuse(
                        "Justificatif introuvable : rattachez d'abord le fichier hors campus avec l'usage JUSTIFICATIF."))
                .flatMap(fichier -> {
                    if (!fichier.estProprietaire(deposantId)) {
                        return Mono.error(new FichierRefuse("Ce justificatif ne vous appartient pas."));
                    }
                    if (fichier.usage() != UsageFichier.JUSTIFICATIF) {
                        return Mono.error(new FichierRefuse("Ce fichier n'est pas un justificatif."));
                    }
                    return Mono.<Void>empty();
                });
    }

    @Override
    public Mono<String> lien(UUID fichierId, UUID institutionId) {
        return (institutionId == null
                ? fichiers.ouvrirPublicApresControle(fichierId, LienSigne.DUREE_MAX)
                : fichiers.ouvrirApresControle(fichierId, institutionId, LienSigne.DUREE_MAX))
                .map(LienSigne::url)
                .onErrorResume(Erreurs.RessourceIntrouvable.class, e -> Mono.empty());
    }

    @Override
    public Mono<String> lienPublic(UUID fichierId) {
        return fichiers.ouvrirPublicApresControle(fichierId, LienSigne.DUREE_MAX)
                .map(LienSigne::url)
                .onErrorResume(Erreurs.RessourceIntrouvable.class, e -> Mono.empty());
    }
}
