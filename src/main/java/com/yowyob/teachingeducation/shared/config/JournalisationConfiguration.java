package com.yowyob.teachingeducation.shared.config;

import com.yowyob.teachingeducation.shared.web.CorrelationIdFilter;
import io.micrometer.context.ContextRegistry;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.reactor.netty.NettyReactiveWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Hooks;
import reactor.netty.http.server.logging.AccessLogArgProvider;
import reactor.netty.http.server.logging.AccessLogFactory;

/**
 * Recopie l'identifiant de corrélation du contexte Reactor vers le MDC des journaux et filtre
 * les chemins sensibles des journaux d'accès HTTP du serveur Netty.
 *
 * Avec WebFlux, une requête change de thread : un MDC posé « à la main » serait perdu ou, pire,
 * attribué à une autre requête. La propagation automatique de Reactor le restaure sur chaque thread
 * qui exécute une étape de la requête.
 */
@Configuration(proxyBeanMethods = false)
public class JournalisationConfiguration {

    static final String PREFIXE_PREVISUALISATION = "/api/public/catalogue/previsualisations";

    static {
        ContextRegistry.getInstance().registerThreadLocalAccessor(
                CorrelationIdFilter.CLE_CONTEXTE,
                () -> MDC.get(CorrelationIdFilter.CLE_CONTEXTE),
                valeur -> MDC.put(CorrelationIdFilter.CLE_CONTEXTE, valeur),
                () -> MDC.remove(CorrelationIdFilter.CLE_CONTEXTE));
        Hooks.enableAutomaticContextPropagation();
    }

    /**
     * Exclut des journaux d'accès Netty les URL contenant un jeton de prévisualisation de cours
     * afin de ne pas exposer ce jeton dans les logs du serveur.
     */
    @Bean
    WebServerFactoryCustomizer<NettyReactiveWebServerFactory> filtreJournalAccesNetty(
            @Value("${reactor.netty.http.server.accessLogEnabled:false}") boolean accesActif) {
        return factory -> factory.addServerCustomizers(httpServer -> httpServer.accessLog(
                accesActif,
                AccessLogFactory.createFilter(JournalisationConfiguration::doitJournaliserAcces)));
    }

    static boolean doitJournaliserAcces(AccessLogArgProvider requete) {
        if (requete == null || requete.uri() == null) {
            return true;
        }
        return !requete.uri().toString().contains(PREFIXE_PREVISUALISATION);
    }
}
