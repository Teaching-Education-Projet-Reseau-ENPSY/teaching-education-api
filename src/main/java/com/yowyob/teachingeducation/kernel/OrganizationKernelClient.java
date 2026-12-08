package com.yowyob.teachingeducation.kernel;

import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Core ORGANIZATION — organisations (nos institutions), membres, invitations.
 *
 * Endpoints disponibles : API_USAGE.md. Mode d'emploi : {@link KernelServiceClient}.
 */
@Component
public class OrganizationKernelClient extends KernelServiceClient {

    public OrganizationKernelClient(WebClient kernelWebClient) {
        super(kernelWebClient, "/api/organizations");
    }
}
