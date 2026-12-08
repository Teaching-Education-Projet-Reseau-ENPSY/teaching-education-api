package com.yowyob.teachingeducation.kernel;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Identité de l'application auprès du Kernel Yowyob (variables KERNEL_*).
 *
 * @param baseUrl  adresse du Kernel
 * @param clientId identifiant de la ClientApplication
 * @param apiKey   clé secrète de la ClientApplication : uniquement en variable d'environnement
 * @param tenantId espace de travail (tenant) de l'application
 */
@ConfigurationProperties(prefix = "yowyob.kernel")
public record KernelClientProperties(String baseUrl, String clientId, String apiKey, String tenantId) {

    public boolean cleConfiguree() {
        return apiKey != null && !apiKey.isBlank();
    }
}
