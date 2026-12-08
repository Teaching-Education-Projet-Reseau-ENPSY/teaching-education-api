package com.yowyob.teachingeducation.exemple.application.port.in;

import com.yowyob.teachingeducation.exemple.domain.Memo;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Cas d'utilisation du module. Aucun paramètre ne désigne l'institution ni l'utilisateur : le
 * service les obtient lui-même du contexte vérifié de la requête. Un appelant ne peut donc pas
 * viser une autre institution.
 */
public interface GererMemosUseCase {

    /** Formateurs et administrateurs de l'institution. */
    Mono<Memo> creer(CreerMemoCommande commande);

    /** Tout membre de l'institution ; plus récents d'abord. */
    Mono<PageReponse<Memo>> lister(PageDemandee page);

    /** Tout membre de l'institution ; 404 si le mémo n'existe pas DANS cette institution. */
    Mono<Memo> consulter(UUID memoId);

    /** L'auteur ou un administrateur de l'institution. */
    Mono<Void> supprimer(UUID memoId);

    record CreerMemoCommande(String titre, String contenu) {
    }
}
