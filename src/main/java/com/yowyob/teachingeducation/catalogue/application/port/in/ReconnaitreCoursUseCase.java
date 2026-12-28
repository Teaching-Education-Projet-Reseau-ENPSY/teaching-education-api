package com.yowyob.teachingeducation.catalogue.application.port.in;

import com.yowyob.teachingeducation.catalogue.domain.Reconnaissance;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Reconnaissance d'un cours PUBLIC (CU49, CU50, RF-PAR-01). L'auteur dépose des justificatifs ;
 * l'administrateur de la plateforme les accepte (badge « reconnue ») ou les refuse avec motif.
 */
public interface ReconnaitreCoursUseCase {

    /**
     * Dépose une demande : de 1 à 10 fichiers M9 d'usage JUSTIFICATIF appartenant à l'auteur, hors
     * campus (422 {@code FICHIER_REFUSE} sinon). Une seule demande en attente par cours (409).
     */
    Mono<Reconnaissance> deposer(UUID coursId, List<UUID> justificatifs);

    /** Demandes du cours, les plus récentes d'abord (auteur). */
    Mono<PageReponse<Reconnaissance>> demandes(UUID coursId, PageDemandee page);

    /** File de la plateforme : demandes dans l'état donné (EN_ATTENTE par défaut), les plus anciennes d'abord. */
    Mono<PageReponse<Reconnaissance>> file(Reconnaissance.Etat etat, PageDemandee page);

    /** Une demande et un lien de lecture signé (15 minutes au plus) par justificatif (administrateur de la plateforme). */
    Mono<Examen> examiner(UUID demandeId);

    Mono<Reconnaissance> accepter(UUID demandeId);

    Mono<Reconnaissance> refuser(UUID demandeId, String motif);

    /** @param liens lien signé par identifiant de fichier ; un fichier disparu n'y figure pas */
    record Examen(Reconnaissance demande, String titreCours, Map<UUID, String> liens) {
    }
}
