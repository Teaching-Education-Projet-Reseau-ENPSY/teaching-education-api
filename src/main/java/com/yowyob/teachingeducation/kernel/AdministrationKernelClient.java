package com.yowyob.teachingeducation.kernel;

import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Core ADMINISTRATION — permissions, rôles par défaut, audit.
 *
 * Endpoints disponibles : API_USAGE.md. Mode d'emploi : {@link KernelServiceClient}.
 */
@Component
public class AdministrationKernelClient extends KernelServiceClient {

    public AdministrationKernelClient(WebClient kernelWebClient) {
        super(kernelWebClient, "/api/administration");
    }
}
