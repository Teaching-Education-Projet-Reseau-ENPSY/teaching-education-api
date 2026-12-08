package com.yowyob.teachingeducation.kernel;

import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Core ROLES — rôles et attributions.
 *
 * Endpoints disponibles : API_USAGE.md. Mode d'emploi : {@link KernelServiceClient}.
 */
@Component
public class RolesKernelClient extends KernelServiceClient {

    public RolesKernelClient(WebClient kernelWebClient) {
        super(kernelWebClient, "/api/roles");
    }
}
