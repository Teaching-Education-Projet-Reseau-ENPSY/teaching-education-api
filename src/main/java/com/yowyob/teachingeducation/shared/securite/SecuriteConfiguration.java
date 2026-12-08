package com.yowyob.teachingeducation.shared.securite;

import com.yowyob.teachingeducation.kernel.KernelClientProperties;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

/**
 * Sécurité de l'API : tout est fermé, sauf les chemins publics listés ici.
 *
 * <p>L'API ne gère aucun mot de passe : l'utilisateur se connecte auprès du Kernel (core AUTH, via
 * le frontend) et envoie le jeton obtenu dans {@code Authorization: Bearer …}. L'API vérifie
 * localement sa signature avec les clés publiques du Kernel (JWKS, mises en cache), son émetteur,
 * sa date d'expiration et son espace de travail. Aucun appel au Kernel n'est fait par requête.
 *
 * <p>Chemins publics (sans jeton) : santé, documentation OpenAPI, et tout ce qui commence par
 * {@code /api/public/} (vérification publique d'un certificat, catalogue public…). Un module qui
 * expose un endpoint public le place sous ce préfixe ; il n'ajoute pas de règle ici.
 */
@Configuration
@EnableWebFluxSecurity
public class SecuriteConfiguration {

    private static final Logger LOGGER = LoggerFactory.getLogger(SecuriteConfiguration.class);

    static final String[] CHEMINS_PUBLICS = {
        "/api/public/**",
        "/actuator/health/**", "/actuator/health", "/actuator/info",
        "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**", "/webjars/**"
    };

    @Bean
    SecurityWebFilterChain chaineSecurite(ServerHttpSecurity http, SecuriteProperties proprietes) {
        return http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .cors(cors -> cors.configurationSource(cors(proprietes)))
                .authorizeExchange(regles -> regles
                        .pathMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .pathMatchers(CHEMINS_PUBLICS).permitAll()
                        .anyExchange().authenticated())
                .oauth2ResourceServer(serveur -> serveur
                        .jwt(jwt -> { })
                        .authenticationEntryPoint(ReponsesSecurite.nonAuthentifie())
                        .accessDeniedHandler(ReponsesSecurite.accesRefuse()))
                .exceptionHandling(erreurs -> erreurs
                        .authenticationEntryPoint(ReponsesSecurite.nonAuthentifie())
                        .accessDeniedHandler(ReponsesSecurite.accesRefuse()))
                .build();
    }

    @Bean
    ReactiveJwtDecoder decodeurJeton(SecuriteProperties proprietes, KernelClientProperties kernel) {
        NimbusReactiveJwtDecoder decodeur = NimbusReactiveJwtDecoder.withJwkSetUri(proprietes.jwksUri()).build();
        decodeur.setJwtValidator(validateurs(proprietes, kernel.tenantId()));
        return decodeur;
    }

    /**
     * Contrôles appliqués à chaque jeton, en plus de la signature. Public pour que les tests
     * appliquent exactement les mêmes.
     */
    public static OAuth2TokenValidator<Jwt> validateurs(SecuriteProperties proprietes, String tenantAttendu) {
        List<OAuth2TokenValidator<Jwt>> liste = new ArrayList<>();
        liste.add(JwtValidators.createDefaultWithIssuer(proprietes.emetteur()));
        if (proprietes.verifierTenant()) {
            liste.add(new ValidateurTenant(tenantAttendu));
        } else {
            LOGGER.warn("Vérification du tenant des jetons DÉSACTIVÉE : à réserver aux tests.");
        }
        return new DelegatingOAuth2TokenValidator<>(liste);
    }

    private static CorsConfigurationSource cors(SecuriteProperties proprietes) {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        if (!proprietes.originesCors().isEmpty()) {
            CorsConfiguration config = new CorsConfiguration();
            config.setAllowedOrigins(proprietes.originesCors());
            config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
            config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Institution-Id", "X-Correlation-Id"));
            config.setExposedHeaders(List.of("X-Correlation-Id"));
            config.setMaxAge(3600L);
            source.registerCorsConfiguration("/**", config);
        }
        return source;
    }
}
