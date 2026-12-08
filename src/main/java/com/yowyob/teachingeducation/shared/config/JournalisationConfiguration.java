package com.yowyob.teachingeducation.shared.config;

import com.yowyob.teachingeducation.shared.web.CorrelationIdFilter;
import io.micrometer.context.ContextRegistry;
import org.slf4j.MDC;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Hooks;

/**
 * Recopie l'identifiant de corrélation du contexte Reactor vers le MDC des journaux.
 *
 * Avec WebFlux, une requête change de thread : un MDC posé « à la main » serait perdu ou, pire,
 * attribué à une autre requête. La propagation automatique de Reactor le restaure sur chaque thread
 * qui exécute une étape de la requête.
 */
@Configuration(proxyBeanMethods = false)
public class JournalisationConfiguration {

    static {
        ContextRegistry.getInstance().registerThreadLocalAccessor(
                CorrelationIdFilter.CLE_CONTEXTE,
                () -> MDC.get(CorrelationIdFilter.CLE_CONTEXTE),
                valeur -> MDC.put(CorrelationIdFilter.CLE_CONTEXTE, valeur),
                () -> MDC.remove(CorrelationIdFilter.CLE_CONTEXTE));
        Hooks.enableAutomaticContextPropagation();
    }
}
