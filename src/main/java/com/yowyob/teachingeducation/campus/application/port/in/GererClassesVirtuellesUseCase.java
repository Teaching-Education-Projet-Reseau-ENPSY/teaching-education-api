package com.yowyob.teachingeducation.campus.application.port.in;

import com.yowyob.teachingeducation.campus.domain.ClasseMembre;
import com.yowyob.teachingeducation.campus.domain.ClasseVirtuelle;
import com.yowyob.teachingeducation.campus.domain.RoleClasse;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface GererClassesVirtuellesUseCase {

    Mono<ClasseVirtuelle> creerClasse(CreerClasseCommande commande);

    Mono<PageReponse<ClasseVirtuelle>> listerClasses(PageDemandee page);

    Mono<ClasseVirtuelle> consulterClasse(UUID classeId);

    Mono<ClasseVirtuelle> archiverClasse(UUID classeId);

    Mono<ClasseMembre> ajouterMembre(UUID classeId, AjouterMembreCommande commande);

    Flux<ClasseMembre> listerMembres(UUID classeId);

    Mono<Void> retirerMembre(UUID classeId, UUID membreId);

    record CreerClasseCommande(String nom, String anneeAcademique, UUID programmeId, UUID matiereId) {
    }

    record AjouterMembreCommande(String utilisateurId, RoleClasse role) {
    }
}
