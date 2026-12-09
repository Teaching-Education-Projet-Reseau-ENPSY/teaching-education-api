package com.yowyob.teachingeducation.plateforme.application.port.in;

import com.yowyob.teachingeducation.plateforme.domain.AccesSupport;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Accès de support en vigueur pour une institution (CU45 / CU46).
 *
 * <p>Les modules (M4, M5…) l'injectent pour laisser l'administrateur de la plateforme consulter
 * les données de l'institution. Ils refusent notes et copies si
 * {@link AccesSupport#notesAutorisees()} ou {@link AccesSupport#copiesAutorisees()} vaut false.
 */
public interface AccesSupportActifPort {

    Mono<AccesSupport> actif(UUID institutionId);
}
