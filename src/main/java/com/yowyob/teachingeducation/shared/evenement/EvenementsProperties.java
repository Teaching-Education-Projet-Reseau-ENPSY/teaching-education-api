package com.yowyob.teachingeducation.shared.evenement;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param relaisActif lance la tâche périodique de livraison (désactivé dans certains tests)
 * @param intervalle délai entre deux passages du relais
 * @param lot nombre maximal d'événements pris par passage
 * @param verrou durée pendant laquelle un événement pris par une instance est réservé
 * @param tentativesMax nombre d'échecs avant l'état ECHEC
 */
@ConfigurationProperties(prefix = "teaching.evenements")
public record EvenementsProperties(Boolean relaisActif, Duration intervalle, Integer lot, Duration verrou,
        Integer tentativesMax) {

    public EvenementsProperties {
        relaisActif = relaisActif == null ? Boolean.TRUE : relaisActif;
        intervalle = intervalle == null ? Duration.ofSeconds(2) : intervalle;
        lot = lot == null ? 50 : lot;
        verrou = verrou == null ? Duration.ofMinutes(2) : verrou;
        tentativesMax = tentativesMax == null ? 10 : tentativesMax;
    }
}
