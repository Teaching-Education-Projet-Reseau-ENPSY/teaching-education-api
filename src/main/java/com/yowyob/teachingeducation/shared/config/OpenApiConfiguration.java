package com.yowyob.teachingeducation.shared.config;

import com.yowyob.teachingeducation.shared.isolation.InstitutionCouranteFilter;
import com.yowyob.teachingeducation.shared.web.CorrelationIdFilter;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.parameters.HeaderParameter;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Documentation OpenAPI (/swagger-ui.html) : jeton du Kernel et en-tête d'institution documentés
 * une fois pour toutes les routes, pour que Swagger UI permette de les essayer.
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfiguration {

    static final String SCHEMA_JETON = "jeton-kernel";

    @Bean
    OpenAPI documentation() {
        return new OpenAPI()
                .info(new Info().title("Teaching/Education API").version("0.1.0")
                        .description("""
                                API de la plateforme Teaching/Education.

                                **Authentification** : jeton JWT obtenu auprès du Kernel Yowyob (core AUTH), \
                                envoyé dans `Authorization: Bearer …`.

                                **Institution** : les routes d'un campus exigent l'en-tête `X-Institution-Id`.

                                **Erreurs** : corps unique `{success, status, error, code, message, details, path, \
                                correlationId, timestamp}`.""" ))
                .components(new Components().addSecuritySchemes(SCHEMA_JETON, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")
                        .description("Jeton émis par le Kernel Yowyob")))
                .addSecurityItem(new SecurityRequirement().addList(SCHEMA_JETON));
    }

    /** Ajoute les en-têtes X-Institution-Id et X-Correlation-Id (facultatifs) à chaque opération. */
    @Bean
    OpenApiCustomizer entetesCommuns() {
        return openApi -> openApi.getPaths().forEach((chemin, item) -> item.readOperations().forEach(op -> {
            if (chemin.startsWith("/api/") && !chemin.startsWith("/api/public/") && !chemin.equals("/api/moi")) {
                op.addParametersItem(new HeaderParameter().name(InstitutionCouranteFilter.EN_TETE).required(false)
                        .description("Institution dans laquelle l'utilisateur agit (UUID) ; obligatoire pour les routes d'un campus")
                        .schema(new StringSchema().format("uuid")));
            }
            op.addParametersItem(new HeaderParameter().name(CorrelationIdFilter.EN_TETE).required(false)
                    .description("Identifiant de corrélation ; généré s'il est absent")
                    .schema(new StringSchema()));
        }));
    }
}
