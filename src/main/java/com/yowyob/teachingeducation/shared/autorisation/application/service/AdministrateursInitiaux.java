package com.yowyob.teachingeducation.shared.autorisation.application.service;

import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

/**
 * Donne le rôle d'administrateur de la plateforme aux utilisateurs Kernel listés dans
 * ADMINISTRATEURS_PLATEFORME (identifiants séparés par des virgules), au démarrage.
 *
 * Sans cela, personne ne pourrait vérifier la première institution. Le rôle n'est jamais retiré
 * automatiquement : retirer un identifiant de la liste ne suffit pas, il faut le retirer en base.
 */
@Component
class AdministrateursInitiaux implements ApplicationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(AdministrateursInitiaux.class);

    private final GererAutorisationsUseCase autorisations;
    private final List<String> identifiants;

    AdministrateursInitiaux(GererAutorisationsUseCase autorisations,
            @Value("${teaching.securite.administrateurs-initiaux:}") List<String> identifiants) {
        this.autorisations = autorisations;
        this.identifiants = identifiants.stream().map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    @Override
    public void run(ApplicationArguments args) {
        if (identifiants.isEmpty()) {
            return;
        }
        Flux.fromIterable(identifiants)
                .concatMap(id -> autorisations.attribuerPlateforme(id, RolePlateforme.ADMINISTRATEUR))
                .then()
                .block();
        LOGGER.info("{} administrateur(s) de la plateforme initialisé(s).", identifiants.size());
    }
}
