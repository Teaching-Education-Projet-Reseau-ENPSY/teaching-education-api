package com.yowyob.teachingeducation.comptes.application.service;

import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.securite.UtilisateurCourant;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import reactor.core.publisher.Mono;

/**
 * Premier contrôle de chaque cas de CU02 : l'utilisateur connecté (401 sinon), qui ne doit être
 * membre d'aucune institution (403 COMPTE_CAMPUS sinon : ses données relèvent de son campus, CU11).
 */
final class ComptePublic {

    private ComptePublic() {
    }

    static Mono<UtilisateurCourant> courant(ContexteRequete contexte, GererAutorisationsUseCase autorisations) {
        return contexte.utilisateur().flatMap(moi -> autorisations.appartenancesDe(moi.id()).hasElements()
                .flatMap(campus -> campus
                        ? Mono.error(new Erreurs.AccesRefuse("COMPTE_CAMPUS",
                                "Ces données relèvent de votre campus : adressez-vous à son administrateur."))
                        : Mono.just(moi)));
    }
}
