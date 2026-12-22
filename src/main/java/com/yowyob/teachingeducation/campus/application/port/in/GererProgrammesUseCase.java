package com.yowyob.teachingeducation.campus.application.port.in;

import com.yowyob.teachingeducation.campus.domain.Matiere;
import com.yowyob.teachingeducation.campus.domain.Programme;
import com.yowyob.teachingeducation.campus.domain.UniteEnseignement;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.math.BigDecimal;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface GererProgrammesUseCase {

    Mono<Programme> creerProgramme(CreerProgrammeCommande commande);

    Mono<PageReponse<Programme>> listerProgrammes(PageDemandee page);

    Mono<Programme> consulterProgramme(UUID programmeId);

    Mono<Programme> publierProgramme(UUID programmeId);

    Mono<Programme> creerNouvelleVersion(UUID programmeId, NouvelleVersionCommande commande);

    Mono<UniteEnseignement> ajouterUe(UUID programmeId, CreerUeCommande commande);

    Flux<UniteEnseignement> listerUes(UUID programmeId);

    Mono<Matiere> ajouterMatiere(UUID ueId, CreerMatiereCommande commande);

    Flux<Matiere> listerMatieres(UUID ueId);

    record CreerProgrammeCommande(String intitule, String annee) {
    }

    record NouvelleVersionCommande(String intitule, String annee) {
    }

    record CreerUeCommande(String code, String intitule, int credits) {
    }

    record CreerMatiereCommande(String formateurId, String intitule, BigDecimal coefficient) {
    }
}