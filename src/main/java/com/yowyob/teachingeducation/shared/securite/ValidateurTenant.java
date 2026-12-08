package com.yowyob.teachingeducation.shared.securite;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Refuse un jeton émis pour un autre espace de travail du Kernel.
 *
 * Le Kernel sert de nombreuses applications : un jeton valide pour l'une d'elles ne doit pas ouvrir
 * la nôtre. Le claim {@code tenantId} doit être celui de notre application (KERNEL_TENANT_ID).
 */
public class ValidateurTenant implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error ERREUR = new OAuth2Error("invalid_token",
            "Le jeton a été émis pour un autre espace de travail.", null);

    private final String tenantAttendu;

    public ValidateurTenant(String tenantAttendu) {
        this.tenantAttendu = tenantAttendu;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        String tenant = jwt.getClaimAsString("tenantId");
        return tenantAttendu != null && tenantAttendu.equalsIgnoreCase(tenant)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(ERREUR);
    }
}
