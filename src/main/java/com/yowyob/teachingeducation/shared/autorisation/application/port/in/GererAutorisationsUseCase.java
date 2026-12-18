package com.yowyob.teachingeducation.shared.autorisation.application.port.in;

import com.yowyob.teachingeducation.shared.autorisation.domain.Appartenance;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import java.util.Set;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Point d'entrée unique pour lire et modifier les droits.
 *
 * <p>Qui l'appelle :
 * <ul>
 *   <li>le module {@code institutions} (M3) : rôles donnés à l'inscription d'une institution, à
 *       l'invitation d'un formateur, à l'import d'étudiants, retirés à la désactivation ;</li>
 *   <li>le socle : {@code ContexteRequete} lit les rôles à chaque requête.</li>
 * </ul>
 * Ces méthodes ne vérifient PAS qui les appelle : c'est le cas d'utilisation appelant qui contrôle
 * d'abord que l'utilisateur courant a le droit de modifier les droits.
 */
public interface GererAutorisationsUseCase {

    Mono<Set<RoleCampus>> rolesDans(String utilisateurId, UUID institutionId);

    /** Identifiants Kernel des utilisateurs titulaires du rôle dans l'institution. */
    Flux<String> utilisateursAyant(UUID institutionId, RoleCampus role);

    Flux<Appartenance> appartenancesDe(String utilisateurId);

    /** Sans effet si le rôle est déjà attribué. */
    Mono<Void> attribuer(UUID institutionId, String utilisateurId, RoleCampus role);

    /** Refusé (DERNIER_ADMINISTRATEUR) s'il s'agit du dernier administrateur de l'institution. */
    Mono<Void> retirer(UUID institutionId, String utilisateurId, RoleCampus role);

    /** Retire tous les rôles de l'utilisateur dans l'institution, avec la même protection. */
    Mono<Void> retirerDeInstitution(UUID institutionId, String utilisateurId);

    Mono<Set<RolePlateforme>> rolesPlateformeDe(String utilisateurId);

    /** Identifiants Kernel des utilisateurs titulaires du rôle plateforme. */
    Flux<String> utilisateursPlateforme(RolePlateforme role);

    Mono<Void> attribuerPlateforme(String utilisateurId, RolePlateforme role);

    Mono<Void> retirerPlateforme(String utilisateurId, RolePlateforme role);
}
